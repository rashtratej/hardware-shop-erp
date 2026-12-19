package com.hardwarestore.erp.warehouse.repository;

import com.hardwarestore.erp.warehouse.entity.StockTransfer;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StockTransferRepository
        extends JpaRepository<StockTransfer, UUID> {

    @Query("""
            select case when count(st) > 0 then true else false end
            from StockTransfer st
            where st.status = 'DRAFT'
              and (
                    st.sourceWarehouse.id = :warehouseId
                    or st.destinationWarehouse.id = :warehouseId
              )
            """)
    boolean existsDraftForWarehouse(
            @Param("warehouseId") UUID warehouseId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select st
            from StockTransfer st
            join fetch st.sourceWarehouse
            join fetch st.destinationWarehouse
            where st.id = :id
            """)
    Optional<StockTransfer> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select st
            from StockTransfer st
            join fetch st.sourceWarehouse
            join fetch st.destinationWarehouse
            where (:status is null or st.status = :status)
              and (:warehouseId is null
                   or st.sourceWarehouse.id = :warehouseId
                   or st.destinationWarehouse.id = :warehouseId)
            """)
    Page<StockTransfer> search(
            @Param("status") String status,
            @Param("warehouseId") UUID warehouseId,
            Pageable pageable
    );

    @Query("""
            select st
            from StockTransfer st
            join fetch st.sourceWarehouse
            join fetch st.destinationWarehouse
            where st.id = :id
            """)
    Optional<StockTransfer> findDetailedById(@Param("id") UUID id);
}
