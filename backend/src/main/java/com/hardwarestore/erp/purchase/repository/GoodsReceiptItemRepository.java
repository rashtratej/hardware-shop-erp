package com.hardwarestore.erp.purchase.repository;

import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GoodsReceiptItemRepository
        extends JpaRepository<GoodsReceiptItem, UUID> {

    List<GoodsReceiptItem> findByGoodsReceiptId(UUID goodsReceiptId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select item from GoodsReceiptItem item where item.id = :id")
    Optional<GoodsReceiptItem> findByIdForUpdate(@Param("id") UUID id);
}
