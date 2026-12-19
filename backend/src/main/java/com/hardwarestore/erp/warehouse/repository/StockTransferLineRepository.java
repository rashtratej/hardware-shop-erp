package com.hardwarestore.erp.warehouse.repository;

import com.hardwarestore.erp.warehouse.entity.StockTransferLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StockTransferLineRepository
        extends JpaRepository<StockTransferLine, UUID> {

    List<StockTransferLine> findByTransferIdOrderById(UUID transferId);
}
