package com.hardwarestore.erp.warehouse.repository;

import com.hardwarestore.erp.warehouse.entity.WarehouseStock;
import com.hardwarestore.erp.warehouse.entity.WarehouseStockId;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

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

    @Query("""
            select case when count(ws) > 0 then true else false end
            from WarehouseStock ws
            where ws.warehouse.id = :warehouseId
              and ws.quantityOnHand > :quantity
            """)
    boolean existsStockAboveQuantity(
            @Param("warehouseId") UUID warehouseId,
            @Param("quantity") java.math.BigDecimal quantity
    );

    @Query("""
            select ws
            from WarehouseStock ws
            join fetch ws.product p
            join fetch p.uom
            where ws.warehouse.id = :warehouseId
              and (:search is null
                   or :search = ''
                   or lower(p.name) like lower(concat('%', :search, '%'))
                   or lower(p.sku) like lower(concat('%', :search, '%')))
            order by p.name asc
            """)
    List<WarehouseStock> findByWarehouseWithProduct(
            @Param("warehouseId") UUID warehouseId,
            @Param("search") String search
    );

    @Query("""
            select ws
            from WarehouseStock ws
            join fetch ws.warehouse
            where ws.product.id = :productId
            order by ws.warehouse.code asc
            """)
    List<WarehouseStock> findAllByProductIdWithWarehouse(
            @Param("productId") UUID productId
    );
}
