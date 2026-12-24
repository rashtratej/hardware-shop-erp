package com.hardwarestore.erp.payables.repository;

import com.hardwarestore.erp.payables.entity.SupplierReturnLine;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface SupplierReturnLineRepository
        extends JpaRepository<SupplierReturnLine, UUID> {

    List<SupplierReturnLine> findBySupplierReturnId(UUID supplierReturnId);

    @Query("""
            select coalesce(sum(line.quantity), 0)
            from SupplierReturnLine line
            where line.goodsReceiptItem.id = :receiptItemId
              and line.supplierReturn.status = 'APPROVED'
            """)
    BigDecimal sumApprovedQuantityByReceiptItemId(
            @Param("receiptItemId") UUID receiptItemId
    );

    @Query("""
            select coalesce(sum(line.quantity), 0)
            from SupplierReturnLine line
            where line.supplierBillItem.id = :billItemId
              and line.supplierReturn.status = 'APPROVED'
            """)
    BigDecimal sumApprovedQuantityBySupplierBillItemId(
            @Param("billItemId") UUID billItemId
    );

    @Query("""
            select coalesce(sum(line.quantity), 0)
            from SupplierReturnLine line
            where line.goodsReceiptItem.id = :receiptItemId
              and line.supplierBillItem is null
              and line.supplierReturn.status = 'APPROVED'
            """)
    BigDecimal sumApprovedUnbilledQuantityByReceiptItemId(
            @Param("receiptItemId") UUID receiptItemId
    );

    @Query("""
            select coalesce(sum(line.quantity), 0)
            from SupplierReturnLine line
            where line.goodsReceiptItem.id = :receiptItemId
              and line.warehouse.id = :warehouseId
              and line.supplierReturn.status = 'APPROVED'
            """)
    BigDecimal sumApprovedQuantityByReceiptItemIdAndWarehouseId(
            @Param("receiptItemId") UUID receiptItemId,
            @Param("warehouseId") UUID warehouseId
    );

}
