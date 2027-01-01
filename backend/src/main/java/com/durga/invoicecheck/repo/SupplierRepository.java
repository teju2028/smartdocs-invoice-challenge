package com.durga.invoicecheck.repo;

import com.durga.invoicecheck.model.Supplier;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {
}
