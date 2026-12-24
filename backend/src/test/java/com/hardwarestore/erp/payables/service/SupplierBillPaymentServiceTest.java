package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.payables.dto.SupplierBillPaymentRequest;
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierBillPayment;
import com.hardwarestore.erp.payables.repository.SupplierBillPaymentRepository;
import com.hardwarestore.erp.payables.repository.SupplierBillRepository;
import com.hardwarestore.erp.payables.repository.SupplierCreditApplicationRepository;
import com.hardwarestore.erp.payment.service.PaymentAccountingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupplierBillPaymentServiceTest {

    @Mock
    private SupplierBillRepository billRepository;

    @Mock
    private SupplierBillPaymentRepository paymentRepository;

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private PaymentAccountingService paymentAccountingService;

    @Mock
    private SupplierCreditApplicationRepository creditApplicationRepository;

    private SupplierBillPaymentService service;
    private SupplierBill bill;
    private AppUser user;

    private final UUID billId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() throws Exception {
        service = new SupplierBillPaymentService(
                billRepository,
                paymentRepository,
                creditApplicationRepository,
                userRepository,
                paymentAccountingService);

        bill = instantiate(SupplierBill.class);
        setField(bill, "id", billId);
        setField(bill, "supplierInvoiceNumber", "SUP-INV-100");
        setField(bill, "status", "ISSUED");
        setField(bill, "grandTotal", new BigDecimal("500.00"));

        user = instantiate(AppUser.class);
        setField(user, "id", userId);

        when(billRepository.findByIdForUpdate(billId))
                .thenReturn(Optional.of(bill));
    }

    @Test
    void recordsPartialPaymentWhenWithinOutstandingBalance() throws Exception {
        when(paymentRepository.sumAmountBySupplierBillId(billId))
                .thenReturn(new BigDecimal("200.00"));
        when(paymentRepository
                .existsBySupplierBillIdAndPaymentReferenceIgnoreCase(
                        billId, "PAY-001"))
                .thenReturn(false);
        when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));
        when(paymentRepository.saveAndFlush(any(SupplierBillPayment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        when(creditApplicationRepository.sumAppliedAmountByBillId(billId))
                .thenReturn(new BigDecimal("0.00"));

        SupplierBillPaymentRequest request =
                new SupplierBillPaymentRequest(
                        new BigDecimal("100.00"),
                        "UPI",
                        "PAY-001",
                        Instant.parse("2026-11-27T10:00:00Z"));

        var response = service.recordPayment(
                billId, request, userId.toString());

        assertNotNull(response);

        var paymentCaptor =
                org.mockito.ArgumentCaptor.forClass(SupplierBillPayment.class);

        verify(paymentRepository).saveAndFlush(paymentCaptor.capture());
        verify(paymentAccountingService)
                .postSupplierBillPayment(paymentCaptor.getValue());
    }

    @Test
    void rejectsPaymentGreaterThanOutstandingBalance() {
        when(paymentRepository.sumAmountBySupplierBillId(billId))
                .thenReturn(new BigDecimal("200.00"));

        when(creditApplicationRepository.sumAppliedAmountByBillId(billId))
                .thenReturn(new BigDecimal("0.00"));

        SupplierBillPaymentRequest request =
                new SupplierBillPaymentRequest(
                        new BigDecimal("300.01"),
                        "UPI",
                        "PAY-OVER",
                        Instant.parse("2026-11-27T10:00:00Z"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.recordPayment(
                        billId, request, userId.toString()));

        verify(paymentRepository, never())
                .saveAndFlush(any(SupplierBillPayment.class));
        verify(userRepository, never()).findById(any());
        verifyNoInteractions(paymentAccountingService);
    }

    @Test
    void rejectsCashPaymentThatExceedsBalanceAfterSupplierCredit() {
        when(paymentRepository.sumAmountBySupplierBillId(billId))
                .thenReturn(new BigDecimal("200.00"));

        when(creditApplicationRepository.sumAppliedAmountByBillId(billId))
                .thenReturn(new BigDecimal("150.00"));

        SupplierBillPaymentRequest request =
                new SupplierBillPaymentRequest(
                        new BigDecimal("150.01"),
                        "UPI",
                        "PAY-AFTER-CREDIT",
                        Instant.parse("2026-11-27T10:00:00Z"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.recordPayment(billId, request, userId.toString()));

        verify(paymentRepository, never())
                .saveAndFlush(any(SupplierBillPayment.class));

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
            Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
