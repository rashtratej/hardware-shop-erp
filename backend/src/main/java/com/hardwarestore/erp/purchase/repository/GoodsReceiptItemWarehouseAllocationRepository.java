package com.hardwarestore.erp.purchase.repository;

import com.hardwarestore.erp.purchase.entity.GoodsReceiptItemWarehouseAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface GoodsReceiptItemWarehouseAllocationRepository
        extends JpaRepository<GoodsReceiptItemWarehouseAllocation, UUID> {

    List<GoodsReceiptItemWarehouseAllocation>
    findByGoodsReceiptItemIdInOrderByGoodsReceiptItemIdAscWarehouseCodeAsc(
            List<UUID> goodsReceiptItemIds
    );

    List<GoodsReceiptItemWarehouseAllocation>
    findByGoodsReceiptItemIdOrderByWarehouseCodeAsc(UUID goodsReceiptItemId);
}
