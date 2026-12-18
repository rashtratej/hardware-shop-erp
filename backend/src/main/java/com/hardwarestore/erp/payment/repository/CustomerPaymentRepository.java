package com.hardwarestore.erp.payment.repository;

import com.hardwarestore.erp.payment.entity.CustomerPayment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerPaymentRepository
        extends JpaRepository<CustomerPayment, UUID> {

    Optional<CustomerPayment> findByIdempotencyKey(UUID idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p from CustomerPayment p
            where p.id = :paymentId
            """)
    Optional<CustomerPayment> findByIdForUpdate(
            @Param("paymentId") UUID paymentId);

    List<CustomerPayment> findByCustomerIdOrderByReceivedAtDesc(UUID customerId);

    @Query("""
            select coalesce(sum(p.amount), 0)
            from CustomerPayment p
            where p.id = :paymentId
            """)
    BigDecimal sumAmountById(@Param("paymentId") UUID paymentId);

    @Query("""
        select coalesce(sum(p.amount), 0)
        from CustomerPayment p
        where p.creditNote.id = :creditNoteId
          and p.paymentType = 'REFUND'
        """)
    BigDecimal sumRefundsByCreditNoteId(
            @Param("creditNoteId") UUID creditNoteId
    );
}
