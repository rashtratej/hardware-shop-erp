package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.payables.dto.SupplierCreditApplicationRequest;
import com.hardwarestore.erp.payables.dto.SupplierCreditRefundRequest;
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierCredit;
import com.hardwarestore.erp.payables.entity.SupplierCreditApplication;
import com.hardwarestore.erp.payables.entity.SupplierCreditRefund;
import com.hardwarestore.erp.payables.repository.SupplierBillPaymentRepository;
import com.hardwarestore.erp.payables.repository.SupplierBillRepository;
import com.hardwarestore.erp.payables.repository.SupplierCreditApplicationRepository;
import com.hardwarestore.erp.payables.repository.SupplierCreditRefundRepository;
import com.hardwarestore.erp.payables.repository.SupplierCreditRepository;
import com.hardwarestore.erp.payment.service.PaymentAccountingService;
import com.hardwarestore.erp.supplier.entity.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupplierCreditSettlementServiceTest {

    @Mock
    private SupplierCreditRepository creditRepository;

    @Mock
    private SupplierCreditApplicationRepository applicationRepository;

    @Mock
    private SupplierCreditRefundRepository refundRepository;

    @Mock
    private SupplierBillRepository billRepository;

    @Mock
    private SupplierBillPaymentRepository billPaymentRepository;

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private PaymentAccountingService paymentAccountingService;

    private SupplierCreditSettlementService service;

    private SupplierCredit credit;
    private SupplierBill bill;
    private Supplier supplier;
    private Supplier otherSupplier;
    private AppUser user;

    private final UUID creditId = UUID.randomUUID();
    private final UUID billId = UUID.randomUUID();
    private final UUID supplierId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() throws Exception {
        service = new SupplierCreditSettlementService(
                creditRepository,
                applicationRepository,
                refundRepository,
                billRepository,
                billPaymentRepository,
                userRepository,
                paymentAccountingService
        );

        supplier = mock(Supplier.class);
        when(supplier.getId()).thenReturn(supplierId);
        when(supplier.getName()).thenReturn("Test Supplier");

        otherSupplier = mock(Supplier.class);
        when(otherSupplier.getId()).thenReturn(UUID.randomUUID());

        credit = mock(SupplierCredit.class);
        when(credit.getId()).thenReturn(creditId);
        when(credit.getCreditNumber()).thenReturn("SCN/2026-27/000001");
        when(credit.getSupplier()).thenReturn(supplier);
        when(credit.getGrandTotal()).thenReturn(new BigDecimal("500.00"));
        when(credit.getStatus()).thenReturn("ISSUED");
        when(credit.getIssueDate())
                .thenReturn(LocalDate.of(2026, 11, 1));

        bill = mock(SupplierBill.class);
        when(bill.getId()).thenReturn(billId);
        when(bill.getSupplier()).thenReturn(supplier);
        when(bill.getStatus()).thenReturn("ISSUED");
        when(bill.getGrandTotal()).thenReturn(new BigDecimal("600.00"));
        when(bill.getSupplierInvoiceNumber()).thenReturn("SUP-INV-001");

        user = mock(AppUser.class);
        when(user.getId()).thenReturn(userId);
        when(user.isActive()).thenReturn(true);

        when(creditRepository.findByIdForUpdate(creditId))
                .thenReturn(Optional.of(credit));

        when(creditRepository.findById(creditId))
                .thenReturn(Optional.of(credit));

        when(billRepository.findByIdForUpdate(billId))
                .thenReturn(Optional.of(bill));

        when(applicationRepository.sumAppliedAmountByCreditId(creditId))
                .thenReturn(BigDecimal.ZERO);

        when(refundRepository.sumRefundedAmountByCreditId(creditId))
                .thenReturn(BigDecimal.ZERO);

        when(applicationRepository.sumAppliedAmountByBillId(billId))
                .thenReturn(BigDecimal.ZERO);

        when(billPaymentRepository.sumAmountBySupplierBillId(billId))
                .thenReturn(BigDecimal.ZERO);

        when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));
    }

    @Test
    void appliesCreditWithinAvailableCreditAndBillOutstanding()
            throws Exception {
        UUID key = UUID.randomUUID();

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(applicationRepository.saveAndFlush(
                any(SupplierCreditApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.applyCredit(
                creditId,
                new SupplierCreditApplicationRequest(
                        billId,
                        new BigDecimal("200.00"),
                        key
                ),
                userId.toString()
        );

        assertNotNull(response);
        assertEquals(creditId, response.supplierCreditId());
        assertEquals(billId, response.supplierBillId());
        assertEquals(0, response.amount().compareTo(
                new BigDecimal("200.00")));

        verify(applicationRepository).saveAndFlush(
                any(SupplierCreditApplication.class));

        verifyNoInteractions(paymentAccountingService);
    }

    @Test
    void rejectsApplicationAboveAvailableCredit() {
        UUID key = UUID.randomUUID();

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(applicationRepository.sumAppliedAmountByCreditId(creditId))
                .thenReturn(new BigDecimal("400.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.applyCredit(
                        creditId,
                        new SupplierCreditApplicationRequest(
                                billId,
                                new BigDecimal("100.01"),
                                key
                        ),
                        userId.toString()
                )
        );

        verify(applicationRepository, never())
                .saveAndFlush(any());

        verifyNoInteractions(paymentAccountingService);
    }

    @Test
    void rejectsApplicationAboveBillOutstanding() {
        UUID key = UUID.randomUUID();

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(billPaymentRepository.sumAmountBySupplierBillId(billId))
                .thenReturn(new BigDecimal("550.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.applyCredit(
                        creditId,
                        new SupplierCreditApplicationRequest(
                                billId,
                                new BigDecimal("100.00"),
                                key
                        ),
                        userId.toString()
                )
        );

        verify(applicationRepository, never())
                .saveAndFlush(any());
    }

    @Test
    void rejectsCreditForDifferentSupplier() {
        UUID key = UUID.randomUUID();

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(bill.getSupplier()).thenReturn(otherSupplier);

        assertThrows(
                ResourceConflictException.class,
                () -> service.applyCredit(
                        creditId,
                        new SupplierCreditApplicationRequest(
                                billId,
                                new BigDecimal("100.00"),
                                key
                        ),
                        userId.toString()
                )
        );

        verify(applicationRepository, never())
                .saveAndFlush(any());
    }

    @Test
    void returnsOriginalApplicationForMatchingIdempotencyReplay() {
        UUID key = UUID.randomUUID();

        SupplierCreditApplication existing =
                mock(SupplierCreditApplication.class);

        when(existing.getSupplierCredit()).thenReturn(credit);
        when(existing.getSupplierBill()).thenReturn(bill);
        when(existing.getAmount()).thenReturn(
                new BigDecimal("100.00"));
        when(existing.getId()).thenReturn(UUID.randomUUID());
        when(existing.getIdempotencyKey()).thenReturn(key);
        when(existing.getAppliedBy()).thenReturn(user);
        when(existing.getAppliedAt()).thenReturn(
                Instant.parse("2026-12-01T10:00:00Z"));

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existing));

        var response = service.applyCredit(
                creditId,
                new SupplierCreditApplicationRequest(
                        billId,
                        new BigDecimal("100.00"),
                        key
                ),
                userId.toString()
        );

        assertEquals(existing.getId(), response.id());

        verify(applicationRepository, never())
                .saveAndFlush(any());

        verifyNoInteractions(paymentAccountingService);
    }

    @Test
    void rejectsIdempotencyReplayWithDifferentAmount() {
        UUID key = UUID.randomUUID();

        SupplierCreditApplication existing =
                mock(SupplierCreditApplication.class);

        when(existing.getSupplierCredit()).thenReturn(credit);
        when(existing.getSupplierBill()).thenReturn(bill);
        when(existing.getAmount()).thenReturn(
                new BigDecimal("100.00"));

        when(applicationRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existing));

        assertThrows(
                ResourceConflictException.class,
                () -> service.applyCredit(
                        creditId,
                        new SupplierCreditApplicationRequest(
                                billId,
                                new BigDecimal("150.00"),
                                key
                        ),
                        userId.toString()
                )
        );

        verify(applicationRepository, never())
                .saveAndFlush(any());
    }

    @Test
    void recordsRefundAndPostsAccounting() throws Exception {
        UUID key = UUID.randomUUID();
        Instant refundedAt = Instant.parse("2026-12-01T10:00:00Z");

        when(refundRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(refundRepository.saveAndFlush(
                any(SupplierCreditRefund.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.refundCredit(
                creditId,
                new SupplierCreditRefundRequest(
                        new BigDecimal("150.00"),
                        "BANK_TRANSFER",
                        "REFUND-001",
                        refundedAt,
                        "Supplier refund",
                        key
                ),
                userId.toString()
        );

        assertNotNull(response);
        assertEquals(creditId, response.supplierCreditId());
        assertEquals("BANK_TRANSFER", response.paymentMethod());

        verify(refundRepository).saveAndFlush(
                any(SupplierCreditRefund.class));

        verify(paymentAccountingService)
                .postSupplierCreditRefund(any(SupplierCreditRefund.class));
    }

    @Test
    void rejectsRefundWithFutureDate() {
        UUID key = UUID.randomUUID();

        Instant futureRefundDate = LocalDate.now(
                java.time.ZoneId.of("Asia/Kolkata")
        ).plusDays(1)
                .atTime(10, 0)
                .atZone(java.time.ZoneId.of("Asia/Kolkata"))
                .toInstant();

        when(refundRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceConflictException.class,
                () -> service.refundCredit(
                        creditId,
                        new SupplierCreditRefundRequest(
                                new BigDecimal("100.00"),
                                "BANK_TRANSFER",
                                "REFUND-FUTURE",
                                futureRefundDate,
                                "Future refund",
                                key
                        ),
                        userId.toString()
                )
        );

        verify(refundRepository, never()).saveAndFlush(any());
        verifyNoInteractions(paymentAccountingService);
    }

    @Test
    void rejectsRefundBeforeCreditIssueDate() {
        UUID key = UUID.randomUUID();

        Instant beforeIssueDate = LocalDate.of(2026, 10, 31)
                .atTime(10, 0)
                .atZone(java.time.ZoneId.of("Asia/Kolkata"))
                .toInstant();

        when(refundRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceConflictException.class,
                () -> service.refundCredit(
                        creditId,
                        new SupplierCreditRefundRequest(
                                new BigDecimal("100.00"),
                                "BANK_TRANSFER",
                                "REFUND-BEFORE-ISSUE",
                                beforeIssueDate,
                                "Refund before credit issue",
                                key
                        ),
                        userId.toString()
                )
        );

        verify(refundRepository, never()).saveAndFlush(any());
        verifyNoInteractions(paymentAccountingService);
    }

    @Test
    void rejectsRefundAboveAvailableCredit() {
        UUID key = UUID.randomUUID();

        when(refundRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(applicationRepository.sumAppliedAmountByCreditId(creditId))
                .thenReturn(new BigDecimal("450.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.refundCredit(
                        creditId,
                        new SupplierCreditRefundRequest(
                                new BigDecimal("100.00"),
                                "BANK_TRANSFER",
                                "REFUND-002",
                                Instant.parse("2026-12-01T10:00:00Z"),
                                null,
                                key
                        ),
                        userId.toString()
                )
        );

        verify(refundRepository, never())
                .saveAndFlush(any());

        verifyNoInteractions(paymentAccountingService);
    }

    @Test
    void rejectsDuplicateRefundReference() {
        UUID key = UUID.randomUUID();

        when(refundRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.empty());

        when(refundRepository
                .existsBySupplierCreditIdAndPaymentReferenceIgnoreCase(
                        creditId, "REFUND-003"))
                .thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.refundCredit(
                        creditId,
                        new SupplierCreditRefundRequest(
                                new BigDecimal("100.00"),
                                "BANK_TRANSFER",
                                "REFUND-003",
                                Instant.parse("2026-12-01T10:00:00Z"),
                                null,
                                key
                        ),
                        userId.toString()
                )
        );

        verify(refundRepository, never())
                .saveAndFlush(any());

        verifyNoInteractions(paymentAccountingService);
    }

    @Test
    void returnsOriginalRefundForMatchingIdempotencyReplay() {
        UUID key = UUID.randomUUID();
        Instant refundedAt = Instant.parse("2026-12-01T10:00:00Z");

        SupplierCreditRefund existing = mock(SupplierCreditRefund.class);

        when(existing.getSupplierCredit()).thenReturn(credit);
        when(existing.getAmount()).thenReturn(new BigDecimal("100.00"));
        when(existing.getPaymentMethod()).thenReturn("BANK_TRANSFER");
        when(existing.getPaymentReference()).thenReturn("REFUND-004");
        when(existing.getRefundedAt()).thenReturn(refundedAt);
        when(existing.getNote()).thenReturn("Supplier refund");
        when(existing.getId()).thenReturn(UUID.randomUUID());
        when(existing.getIdempotencyKey()).thenReturn(key);
        when(existing.getRecordedBy()).thenReturn(user);

        when(refundRepository.findByIdempotencyKey(key))
                .thenReturn(Optional.of(existing));

        var response = service.refundCredit(
                creditId,
                new SupplierCreditRefundRequest(
                        new BigDecimal("100.00"),
                        "BANK_TRANSFER",
                        "REFUND-004",
                        refundedAt,
                        "Supplier refund",
                        key
                ),
                userId.toString()
        );

        assertEquals(existing.getId(), response.id());

        verify(refundRepository, never())
                .saveAndFlush(any());

        verifyNoInteractions(paymentAccountingService);
    }

    private static <T> T instantiate(Class<T> type) throws Exception {
        Constructor<T> constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        return constructor.newInstance();
    }

    private static void setField(
            Object target,
            String fieldName,
            Object value
    ) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
