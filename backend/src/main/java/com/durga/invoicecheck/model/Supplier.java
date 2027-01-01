package com.durga.invoicecheck.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;

// The supplier record we already trust. In a real system this would come
// from the finance system's supplier master, here we seed a few rows.
@Entity
public class Supplier {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String email;
    private String sortCode;
    private String accountNumber;
    private BigDecimal typicalMin;
    private BigDecimal typicalMax;
    private String currency;
    private BigDecimal poRequiredAbove;

    public Supplier() {
    }

    public Supplier(String name, String email, String sortCode, String accountNumber,
                    BigDecimal typicalMin, BigDecimal typicalMax, String currency,
                    BigDecimal poRequiredAbove) {
        this.name = name;
        this.email = email;
        this.sortCode = sortCode;
        this.accountNumber = accountNumber;
        this.typicalMin = typicalMin;
        this.typicalMax = typicalMax;
        this.currency = currency;
        this.poRequiredAbove = poRequiredAbove;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getSortCode() { return sortCode; }
    public String getAccountNumber() { return accountNumber; }
    public BigDecimal getTypicalMin() { return typicalMin; }
    public BigDecimal getTypicalMax() { return typicalMax; }
    public String getCurrency() { return currency; }
    public BigDecimal getPoRequiredAbove() { return poRequiredAbove; }
}
