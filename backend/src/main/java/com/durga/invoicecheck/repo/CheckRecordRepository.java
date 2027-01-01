package com.durga.invoicecheck.repo;

import com.durga.invoicecheck.model.CheckRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CheckRecordRepository extends JpaRepository<CheckRecord, Long> {
    List<CheckRecord> findAllByOrderByCheckedAtDesc();
}
