package com.hardwarestore.erp.sales.repository;

import com.hardwarestore.erp.sales.entity.SalesOrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SalesOrderItemRepository
        extends JpaRepository<SalesOrderItem, UUID> {

    List<SalesOrderItem> findBySalesOrderIdOrderByLineNumber(UUID salesOrderId);

    void deleteBySalesOrderId(UUID salesOrderId);
}
