package com.hardwarestore.erp.sales.repository;

import com.hardwarestore.erp.sales.entity.SalesOrderItemDispatchAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SalesOrderItemDispatchAllocationRepository
        extends JpaRepository<SalesOrderItemDispatchAllocation, UUID> {

    List<SalesOrderItemDispatchAllocation>
    findBySalesOrderItemIdInOrderBySalesOrderItemIdAscWarehouseCodeAsc(
            List<UUID> salesOrderItemIds
    );

    List<SalesOrderItemDispatchAllocation>
    findBySalesOrderItemIdOrderByWarehouseCodeAsc(UUID salesOrderItemId);

    void deleteBySalesOrderItemIdIn(List<UUID> salesOrderItemIds);
}
