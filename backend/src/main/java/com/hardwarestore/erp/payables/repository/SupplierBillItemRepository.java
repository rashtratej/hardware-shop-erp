package com.hardwarestore.erp.payables.repository;

import com.hardwarestore.erp.payables.entity.SupplierBillItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface SupplierBillItemRepository
        extends JpaRepository<SupplierBillItem, UUID> {

    List<SupplierBillItem> findBySupplierBillId(UUID supplierBillId);

    boolean existsByGoodsReceiptItemId(UUID goodsReceiptItemId);

    @Query("select coalesce(sum(item.billedQuantity), 0) " +
           "from SupplierBillItem item " +
           "where item.goodsReceiptItem.id = :receiptItemId " +
           "and item.supplierBill.status <> 'VOID'")
    BigDecimal sumNonVoidedBilledQuantity(
            @Param("receiptItemId") UUID receiptItemId);
}
