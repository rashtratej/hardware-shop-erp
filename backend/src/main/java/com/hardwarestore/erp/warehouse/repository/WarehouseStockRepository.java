package com.hardwarestore.erp.warehouse.repository;

import com.hardwarestore.erp.warehouse.entity.WarehouseStock;
import com.hardwarestore.erp.warehouse.entity.WarehouseStockId;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface WarehouseStockRepository
        extends JpaRepository<WarehouseStock, WarehouseStockId> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select ws
            from WarehouseStock ws
            where ws.id = :id
            """)
    Optional<WarehouseStock> findByIdForUpdate(
            @Param("id") WarehouseStockId id
    );
}
