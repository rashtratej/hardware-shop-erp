package com.hardwarestore.erp.sales.repository;

import com.hardwarestore.erp.sales.entity.SalesOrder;
import com.hardwarestore.erp.sales.entity.SalesOrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SalesOrderRepository
        extends JpaRepository<SalesOrder, UUID> {

    @Query("""
            SELECT o FROM SalesOrder o
            WHERE (:status IS NULL OR o.status = :status)
              AND (:customerId IS NULL OR o.customer.id = :customerId)
            """)
    Page<SalesOrder> search(
            @Param("status") SalesOrderStatus status,
            @Param("customerId") UUID customerId,
            Pageable pageable
    );

    @Query("""
            SELECT o FROM SalesOrder o
            JOIN FETCH o.customer
            WHERE o.id = :id
            """)
    Optional<SalesOrder> findDetailedById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM SalesOrder o WHERE o.id = :id")
    Optional<SalesOrder> findByIdForUpdate(@Param("id") UUID id);
}
