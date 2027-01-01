package com.durga.invoicecheck;

import com.durga.invoicecheck.dto.Dtos.CheckRequest;
import com.durga.invoicecheck.dto.Dtos.CheckResponse;
import com.durga.invoicecheck.dto.Dtos.InvoiceDto;
import com.durga.invoicecheck.dto.Dtos.PastInvoice;
import com.durga.invoicecheck.dto.Dtos.SupplierDto;
import com.durga.invoicecheck.repo.CheckRecordRepository;
import com.durga.invoicecheck.service.InvoiceCheckService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

// Rules test, no Spring needed - repo is mocked, save() just echoes back.
class InvoiceCheckServiceTest {

    private InvoiceCheckService service;

    private final SupplierDto harbour = new SupplierDto(
            "Harbour IT Services Ltd", "billing@harbourit.co.uk",
            "30-96-54", "73120485",
            new BigDecimal("8000"), new BigDecimal("30000"), "GBP",
            new BigDecimal("10000"));

    @BeforeEach
    void setUp() {
        CheckRecordRepository repo = Mockito.mock(CheckRecordRepository.class);
        when(repo.findAll()).thenReturn(List.of());
        when(repo.save(any())).thenAnswer(call -> call.getArgument(0));
        service = new InvoiceCheckService(repo);
    }

    @Test
    void changedBankDigitIsHeld() {
        // the £48k example: one digit changed + lookalike domain + urgency
        InvoiceDto inv = new InvoiceDto("HIT-881", "Harbour IT Services Ltd",
                "billing@harbour-it.co.uk", "30-96-54", "73120486",
                new BigDecimal("48000"), "GBP",
                LocalDate.now().minusDays(2), LocalDate.now().plusDays(5),
                "", "URGENT: our bank details have changed, please pay today.");

        CheckResponse res = service.check(new CheckRequest(harbour, inv, List.of()));

        assertEquals("HOLD", res.verdict());
        assertTrue(res.flags().stream()
                .anyMatch(f -> f.code().equals("bank-account-changed")
                        && f.message().contains("ONE digit")));
        assertTrue(res.flags().stream()
                .anyMatch(f -> f.code().equals("email-domain-mismatch")));
    }

    @Test
    void cleanInvoiceCanBePaid() {
        SupplierDto northgate = new SupplierDto(
                "Northgate Facilities Ltd", "accounts@northgatefacilities.co.uk",
                "20-45-77", "48291356",
                new BigDecimal("2000"), new BigDecimal("9000"), "GBP",
                new BigDecimal("10000"));
        InvoiceDto inv = new InvoiceDto("INV-2041", "Northgate Facilities Ltd",
                "accounts@northgatefacilities.co.uk", "20-45-77", "48291356",
                new BigDecimal("6340.18"), "GBP",
                LocalDate.now().minusDays(3), LocalDate.now().plusDays(27),
                "", "December cleaning contract.");

        CheckResponse res = service.check(new CheckRequest(northgate, inv, List.of()));

        assertEquals("PAY", res.verdict());
        assertEquals(0, res.criticalCount());
    }

    @Test
    void duplicateInvoiceNumberIsHeld() {
        InvoiceDto inv = new InvoiceDto("HIT-842", "Harbour IT Services Ltd",
                "billing@harbourit.co.uk", "30-96-54", "73120485",
                new BigDecimal("21450.00"), "GBP",
                LocalDate.now().minusDays(1), LocalDate.now().plusDays(20),
                "PO-991", "Resent copy.");
        List<PastInvoice> history = List.of(new PastInvoice(
                "HIT-842", "Harbour IT Services Ltd",
                new BigDecimal("21450.00"), LocalDate.of(2026, 11, 30)));

        CheckResponse res = service.check(new CheckRequest(harbour, inv, history));

        assertEquals("HOLD", res.verdict());
        assertTrue(res.flags().stream()
                .anyMatch(f -> f.code().equals("duplicate-invoice-number")));
    }
}
