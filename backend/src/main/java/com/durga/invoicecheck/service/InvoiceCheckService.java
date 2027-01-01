package com.durga.invoicecheck.service;

import com.durga.invoicecheck.dto.Dtos.CheckRequest;
import com.durga.invoicecheck.dto.Dtos.CheckResponse;
import com.durga.invoicecheck.dto.Dtos.FlagDto;
import com.durga.invoicecheck.dto.Dtos.InvoiceDto;
import com.durga.invoicecheck.dto.Dtos.PastInvoice;
import com.durga.invoicecheck.dto.Dtos.SupplierDto;
import com.durga.invoicecheck.model.CheckRecord;
import com.durga.invoicecheck.repo.CheckRecordRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

// The actual checking rules. Same rules as logic.js on the frontend -
// I kept the flag codes identical so both sides speak the same language.
// Idea is simple: compare the invoice that just arrived against the
// supplier record we already trust, and explain every mismatch.
@Service
public class InvoiceCheckService {

    private static final Logger log = LoggerFactory.getLogger(InvoiceCheckService.class);

    private static final Pattern PRESSURE_WORDS = Pattern.compile(
            "\\b(urgent|immediately|today only|final notice|overdue|pay now|bank details (have )?changed|new bank|updated bank)\\b",
            Pattern.CASE_INSENSITIVE);

    private final CheckRecordRepository checkRepo;

    public InvoiceCheckService(CheckRecordRepository checkRepo) {
        this.checkRepo = checkRepo;
    }

    @Transactional
    public CheckResponse check(CheckRequest req) {
        SupplierDto sup = req.supplier();
        InvoiceDto inv = req.invoice();
        log.info("checking invoice {} from {} amount {}", inv.number(), sup.name(), inv.amount());

        // history = what the caller sent + everything we saved before.
        // That way checking the same invoice twice gets flagged the 2nd time.
        List<PastInvoice> history = new ArrayList<>();
        if (req.history() != null) history.addAll(req.history());
        for (CheckRecord old : checkRepo.findAll()) {
            history.add(new PastInvoice(old.getInvoiceNumber(), old.getSupplierName(),
                    old.getAmount(), old.getInvoiceDate()));
        }

        List<FlagDto> flags = runRules(sup, inv, history);

        long critical = flags.stream().filter(f -> f.level().equals("critical")).count();
        long warnings = flags.stream().filter(f -> f.level().equals("warning")).count();

        String verdict;
        String headline;
        if (critical > 0) {
            verdict = "HOLD";
            headline = "Do not pay yet - critical mismatch found.";
        } else if (warnings >= 2) {
            verdict = "SECOND LOOK";
            headline = "Several smaller flags add up - get a second pair of eyes.";
        } else if (warnings == 1) {
            verdict = "SECOND LOOK";
            headline = "One flag to check before paying.";
        } else {
            verdict = "PAY";
            headline = "Matches the supplier record; no flags raised.";
        }

        // save to audit trail before returning, even for PAY.
        // If it is not saved, nobody can prove later what was checked.
        String reasons = String.join(" | ",
                flags.stream().map(f -> f.code() + ": " + f.message()).toList());
        String supplierName = isBlank(inv.supplierName()) ? sup.name() : inv.supplierName();
        CheckRecord saved = checkRepo.save(new CheckRecord(
                Instant.now(), verdict, inv.number(), supplierName,
                inv.amount(), inv.date(), reasons));

        if (verdict.equals("HOLD")) {
            log.warn("invoice {} HELD ({} critical): {}", inv.number(), critical, reasons);
        } else {
            log.info("invoice {} -> {} ({} warnings)", inv.number(), verdict, warnings);
        }

        return new CheckResponse(saved.getId(), verdict, headline, flags,
                (int) critical, (int) warnings, saved.getCheckedAt());
    }

    // package-private so the unit test can call the rules directly
    List<FlagDto> runRules(SupplierDto sup, InvoiceDto inv, List<PastInvoice> history) {
        List<FlagDto> flags = new ArrayList<>();
        BigDecimal amount = inv.amount();
        LocalDate today = LocalDate.now();

        // --- bank details first, this is where the money gets lost ---
        if (!digits(inv.accountNumber()).equals(digits(sup.accountNumber()))) {
            int diff = digitDifferences(inv.accountNumber(), sup.accountNumber());
            if (diff == 1) {
                flags.add(flag("critical", "bank-account-changed",
                        "Bank account differs from the supplier record by ONE digit ("
                                + sup.accountNumber() + " -> " + inv.accountNumber()
                                + "). A single changed digit is a classic fraud / misdirection pattern"
                                + " - verify by phone using a known number, never the number on this invoice."));
            } else {
                flags.add(flag("critical", "bank-account-changed",
                        "Bank account on the invoice (" + inv.accountNumber()
                                + ") does not match the supplier record (" + sup.accountNumber() + ")."));
            }
        }
        if (!digits(inv.sortCode()).equals(digits(sup.sortCode()))) {
            flags.add(flag("critical", "sort-code-changed",
                    "Sort code differs from the supplier record ("
                            + sup.sortCode() + " -> " + inv.sortCode() + ")."));
        }

        // --- who sent it ---
        String invDomain = domainOf(inv.email());
        String supDomain = domainOf(sup.email());
        if (!invDomain.isEmpty() && !supDomain.isEmpty() && !invDomain.equals(supDomain)) {
            boolean lookalike = levenshtein(invDomain, supDomain) <= 2;
            flags.add(flag("critical", "email-domain-mismatch",
                    "Invoice came from " + inv.email() + ", but the supplier record is " + sup.email()
                            + (lookalike
                               ? " - the domains are near-identical, which suggests a lookalike/spoofed sender."
                               : ".")));
        }
        if (!isBlank(inv.supplierName()) && !similarName(inv.supplierName(), sup.name())) {
            flags.add(flag("warning", "name-mismatch",
                    "Supplier name on invoice (\"" + inv.supplierName()
                            + "\") does not closely match the record (\"" + sup.name() + "\")."));
        }

        // --- duplicates ---
        String nameToMatch = isBlank(inv.supplierName()) ? sup.name() : inv.supplierName();
        for (PastInvoice old : history) {
            if (norm(old.number()).equals(norm(inv.number()))
                    && similarName(old.supplierName(), nameToMatch)) {
                flags.add(flag("critical", "duplicate-invoice-number",
                        "Invoice number " + inv.number() + " has been seen before for this supplier ("
                                + money(old.amount()) + ", "
                                + (old.date() == null ? "date unknown" : old.date())
                                + "). Possible duplicate payment."));
                break;
            }
        }
        for (PastInvoice old : history) {
            boolean sameAmount = old.amount() != null
                    && old.amount().subtract(amount).abs().compareTo(new BigDecimal("0.005")) < 0;
            if (!norm(old.number()).equals(norm(inv.number())) && sameAmount
                    && similarName(old.supplierName(), nameToMatch)) {
                flags.add(flag("warning", "duplicate-amount",
                        "Same amount (" + money(amount) + ") as earlier invoice " + old.number()
                                + " from this supplier under a different invoice number."));
                break;
            }
        }

        // --- amount sanity ---
        BigDecimal max = sup.typicalMax();
        if (max != null && max.signum() > 0 && amount.compareTo(max.multiply(BigDecimal.valueOf(3))) > 0) {
            flags.add(flag("critical", "amount-far-above-typical",
                    money(amount) + " is more than 3x this supplier's typical maximum (" + money(max) + ")."));
        } else if (max != null && max.signum() > 0 && amount.compareTo(max) > 0) {
            flags.add(flag("warning", "amount-above-typical",
                    money(amount) + " is above this supplier's typical range ("
                            + money(sup.typicalMin()) + "-" + money(max) + ")."));
        }
        // round thousands look made up, real invoices usually have pence
        if (amount.compareTo(BigDecimal.valueOf(10000)) >= 0
                && amount.remainder(BigDecimal.valueOf(1000)).signum() == 0) {
            flags.add(flag("warning", "round-amount",
                    money(amount) + " is an unusually round amount for a supplier invoice."));
        }
        if (amount.compareTo(BigDecimal.valueOf(45000)) >= 0
                && amount.compareTo(BigDecimal.valueOf(50000)) < 0) {
            flags.add(flag("warning", "just-under-threshold",
                    money(amount) + " sits just under a £50,000 approval threshold"
                            + " - a pattern used to avoid extra sign-off."));
        }
        BigDecimal poAbove = sup.poRequiredAbove() == null
                ? BigDecimal.valueOf(10000) : sup.poRequiredAbove();
        if (amount.compareTo(poAbove) > 0 && isBlank(inv.poNumber())) {
            flags.add(flag("warning", "missing-po",
                    "No PO number, although amounts over " + money(poAbove) + " normally need one."));
        }
        if (!isBlank(inv.currency()) && !isBlank(sup.currency())
                && !inv.currency().equalsIgnoreCase(sup.currency())) {
            flags.add(flag("warning", "currency-mismatch",
                    "Invoice currency (" + inv.currency() + ") differs from supplier record ("
                            + sup.currency() + ")."));
        }

        // --- dates ---
        if (inv.date() == null) {
            flags.add(flag("warning", "missing-date", "Invoice date is missing or invalid."));
        } else {
            if (inv.date().isAfter(today)) {
                flags.add(flag("warning", "future-date",
                        "Invoice date " + inv.date() + " is in the future."));
            }
            long ageDays = ChronoUnit.DAYS.between(inv.date(), today);
            if (ageDays > 90) {
                flags.add(flag("warning", "old-invoice",
                        "Invoice is " + ageDays + " days old"
                                + " - check it has not already been paid or superseded."));
            }
            DayOfWeek day = inv.date().getDayOfWeek();
            if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) {
                flags.add(flag("info", "weekend-date",
                        "Invoice is dated on a weekend (weak signal on its own)."));
            }
            if (inv.dueDate() != null && inv.dueDate().isBefore(inv.date())) {
                flags.add(flag("warning", "due-before-issue",
                        "Due date is before the invoice date."));
            }
        }

        // --- pressure language in the notes ---
        if (inv.notes() != null && PRESSURE_WORDS.matcher(inv.notes()).find()) {
            flags.add(flag("warning", "pressure-language",
                    "Notes use urgency / \"bank details changed\" language"
                            + " - slow down and verify out of band."));
        }

        return flags;
    }

    // ---- small helpers, same behaviour as logic.js ----

    private FlagDto flag(String level, String code, String message) {
        return new FlagDto(level, code, message);
    }

    static String digits(String v) {
        return v == null ? "" : v.replaceAll("\\D", "");
    }

    static int digitDifferences(String a, String b) {
        String x = digits(a), y = digits(b);
        if (x.length() != y.length()) return Math.max(x.length(), y.length());
        int diff = 0;
        for (int i = 0; i < x.length(); i++) {
            if (x.charAt(i) != y.charAt(i)) diff++;
        }
        return diff;
    }

    static String norm(String v) {
        if (v == null) return "";
        return v.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9@.]+", " ")
                .replaceAll("\\s+", " ").trim();
    }

    static String domainOf(String email) {
        if (email == null) return "";
        int at = email.lastIndexOf('@');
        return at < 0 ? "" : email.substring(at + 1).trim().toLowerCase(Locale.ROOT);
    }

    // classic edit distance, used for lookalike domains and name matching
    static int levenshtein(String a, String b) {
        a = norm(a);
        b = norm(b);
        int[][] dp = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) dp[i][0] = i;
        for (int j = 0; j <= b.length(); j++) dp[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost);
            }
        }
        return dp[a.length()][b.length()];
    }

    static boolean similarName(String a, String b) {
        String x = stripCompanySuffix(a);
        String y = stripCompanySuffix(b);
        if (x.equals(y)) return true;
        int allowed = Math.max(1, (int) (Math.max(x.length(), y.length()) * 0.15));
        return levenshtein(x, y) <= allowed;
    }

    private static String stripCompanySuffix(String v) {
        return norm(v).replaceAll("\\b(ltd|limited|plc|llp|inc|company|co)\\b", "")
                .replaceAll("\\s+", " ").trim();
    }

    private static boolean isBlank(String v) {
        return v == null || v.isBlank();
    }

    static String money(BigDecimal n) {
        if (n == null) return "£0.00";
        return NumberFormat.getCurrencyInstance(Locale.UK).format(n);
    }
}
