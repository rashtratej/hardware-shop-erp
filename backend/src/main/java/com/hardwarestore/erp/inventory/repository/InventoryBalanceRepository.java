package com.hardwarestore.erp.inventory.repository;

import com.hardwarestore.erp.inventory.entity.InventoryBalance;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InventoryBalanceRepository
        extends JpaRepository<InventoryBalance, UUID> {

    Optional<InventoryBalance> findByProductId(UUID productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select ib
            from InventoryBalance ib
            where ib.product.id = :productId
            """)
    Optional<InventoryBalance> findByProductIdForUpdate(
            @Param("productId") UUID productId
    );

    List<InventoryBalance> findAllByProduct_IdIn(
            java.util.Collection<java.util.UUID> productIds
    );
}