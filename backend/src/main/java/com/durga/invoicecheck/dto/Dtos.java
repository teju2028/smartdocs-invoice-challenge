package com.durga.invoicecheck.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

// Keeping the request/response shapes in one file, they are small.
// Field names match what the frontend (logic.js) already uses.
public class Dtos {

    public record SupplierDto(
            @NotBlank(message = "supplier name is required") String name,
            @Email(message = "supplier email looks wrong") String email,
            String sortCode,
            String accountNumber,
            BigDecimal typicalMin,
            BigDecimal typicalMax,
            String currency,
            BigDecimal poRequiredAbove) {
    }

    public record InvoiceDto(
            @NotBlank(message = "invoice number is required") String number,
            String supplierName,
            @Email(message = "sender email looks wrong") String email,
            String sortCode,
            String accountNumber,
            @NotNull(message = "amount is required")
            @Positive(message = "amount must be more than zero") BigDecimal amount,
            String currency,
            LocalDate date,
            LocalDate dueDate,
            String poNumber,
            String notes) {
    }

    // an invoice we have seen before, used for the duplicate checks
    public record PastInvoice(String number, String supplierName, BigDecimal amount, LocalDate date) {
    }

    public record CheckRequest(
            @Valid @NotNull(message = "supplier record is required") SupplierDto supplier,
            @Valid @NotNull(message = "invoice is required") InvoiceDto invoice,
            List<PastInvoice> history) {
    }

    public record FlagDto(String level, String code, String message) {
    }

    public record CheckResponse(
            Long id,
            String verdict,          // PAY / HOLD / SECOND LOOK
            String headline,
            List<FlagDto> flags,
            int criticalCount,
            int warningCount,
            Instant checkedAt) {
    }

    public record AuditEntryDto(
            Long id,
            Instant checkedAt,
            String verdict,
            String invoiceNumber,
            String supplier,
            BigDecimal amount,
            List<String> reasons) {
    }

    public record ApiError(int status, String error, List<String> details, Instant at) {
    }
}
