package com.durga.invoicecheck.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

// One row per check we ran = the audit trail. Also doubles as the
// "invoices seen before" history for duplicate detection.
@Entity
public class CheckRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Instant checkedAt;
    private String verdict;
    private String invoiceNumber;
    private String supplierName;
    private BigDecimal amount;
    private LocalDate invoiceDate;

    // flag codes + messages joined with " | ", simple on purpose.
    // If we needed to query by flag later I would make a child table.
    @Column(length = 4000)
    private String reasons;

    public CheckRecord() {
    }

    public CheckRecord(Instant checkedAt, String verdict, String invoiceNumber,
                       String supplierName, BigDecimal amount, LocalDate invoiceDate,
                       String reasons) {
        this.checkedAt = checkedAt;
        this.verdict = verdict;
        this.invoiceNumber = invoiceNumber;
        this.supplierName = supplierName;
        this.amount = amount;
        this.invoiceDate = invoiceDate;
        this.reasons = reasons;
    }

    public Long getId() { return id; }
    public Instant getCheckedAt() { return checkedAt; }
    public String getVerdict() { return verdict; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public String getSupplierName() { return supplierName; }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getInvoiceDate() { return invoiceDate; }
    public String getReasons() { return reasons; }
}
