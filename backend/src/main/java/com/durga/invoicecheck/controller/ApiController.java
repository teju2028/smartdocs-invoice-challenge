package com.durga.invoicecheck.controller;

import com.durga.invoicecheck.dto.Dtos.AuditEntryDto;
import com.durga.invoicecheck.dto.Dtos.CheckRequest;
import com.durga.invoicecheck.dto.Dtos.CheckResponse;
import com.durga.invoicecheck.dto.Dtos.SupplierDto;
import com.durga.invoicecheck.model.CheckRecord;
import com.durga.invoicecheck.repo.CheckRecordRepository;
import com.durga.invoicecheck.repo.SupplierRepository;
import com.durga.invoicecheck.service.InvoiceCheckService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

// Three endpoints, that is all the page needs:
//   POST /api/checks     run a check, saves it to the audit trail
//   GET  /api/audit      past checks, newest first
//   GET  /api/suppliers  supplier records we trust (seeded)
// CORS is open because the frontend is a plain html file opened locally.
@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class ApiController {

    private static final Logger log = LoggerFactory.getLogger(ApiController.class);

    private final InvoiceCheckService checkService;
    private final CheckRecordRepository checkRepo;
    private final SupplierRepository supplierRepo;

    public ApiController(InvoiceCheckService checkService,
                         CheckRecordRepository checkRepo,
                         SupplierRepository supplierRepo) {
        this.checkService = checkService;
        this.checkRepo = checkRepo;
        this.supplierRepo = supplierRepo;
    }

    @PostMapping("/checks")
    @ResponseStatus(HttpStatus.CREATED)
    public CheckResponse runCheck(@Valid @RequestBody CheckRequest request) {
        return checkService.check(request);
    }

    @GetMapping("/audit")
    public List<AuditEntryDto> auditTrail() {
        List<CheckRecord> rows = checkRepo.findAllByOrderByCheckedAtDesc();
        log.debug("audit trail requested, {} rows", rows.size());
        return rows.stream().map(r -> new AuditEntryDto(
                r.getId(),
                r.getCheckedAt(),
                r.getVerdict(),
                r.getInvoiceNumber(),
                r.getSupplierName(),
                r.getAmount(),
                (r.getReasons() == null || r.getReasons().isBlank())
                        ? List.of()
                        : Arrays.asList(r.getReasons().split(" \\| "))
        )).toList();
    }

    @GetMapping("/suppliers")
    public List<SupplierDto> suppliers() {
        return supplierRepo.findAll().stream().map(s -> new SupplierDto(
                s.getName(), s.getEmail(), s.getSortCode(), s.getAccountNumber(),
                s.getTypicalMin(), s.getTypicalMax(), s.getCurrency(), s.getPoRequiredAbove()
        )).toList();
    }
}
