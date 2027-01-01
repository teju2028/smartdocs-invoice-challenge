package com.durga.invoicecheck.config;

import com.durga.invoicecheck.model.CheckRecord;
import com.durga.invoicecheck.model.Supplier;
import com.durga.invoicecheck.repo.CheckRecordRepository;
import com.durga.invoicecheck.repo.SupplierRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

// Seeds the same suppliers/examples the frontend uses, plus a couple of
// old checks so duplicate detection has something to bite on.
// Runs every start because H2 is in-memory.
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final SupplierRepository supplierRepo;
    private final CheckRecordRepository checkRepo;

    public DataSeeder(SupplierRepository supplierRepo, CheckRecordRepository checkRepo) {
        this.supplierRepo = supplierRepo;
        this.checkRepo = checkRepo;
    }

    @Override
    public void run(String... args) {
        if (supplierRepo.count() > 0) return; // already seeded

        supplierRepo.save(new Supplier("Northgate Facilities Ltd",
                "accounts@northgatefacilities.co.uk", "20-45-77", "48291356",
                new BigDecimal("2000"), new BigDecimal("9000"), "GBP",
                new BigDecimal("10000")));
        supplierRepo.save(new Supplier("Harbour IT Services Ltd",
                "billing@harbourit.co.uk", "30-96-54", "73120485",
                new BigDecimal("8000"), new BigDecimal("30000"), "GBP",
                new BigDecimal("10000")));
        supplierRepo.save(new Supplier("Meadow Print Co",
                "hello@meadowprint.co.uk", "40-12-09", "90551127",
                new BigDecimal("500"), new BigDecimal("6000"), "GBP",
                new BigDecimal("10000")));

        // two invoices paid last month, so re-sending them flags as duplicate
        checkRepo.save(new CheckRecord(
                Instant.now().minus(14, ChronoUnit.DAYS), "PAY", "INV-1987",
                "Northgate Facilities Ltd", new BigDecimal("6102.44"),
                LocalDate.of(2026, 11, 18), ""));
        checkRepo.save(new CheckRecord(
                Instant.now().minus(9, ChronoUnit.DAYS), "PAY", "HIT-842",
                "Harbour IT Services Ltd", new BigDecimal("21450.00"),
                LocalDate.of(2026, 11, 30), ""));

        log.info("seeded {} suppliers and {} past checks",
                supplierRepo.count(), checkRepo.count());
    }
}
