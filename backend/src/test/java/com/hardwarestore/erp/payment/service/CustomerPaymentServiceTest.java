package com.hardwarestore.erp.payment.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.customer.repository.CustomerRepository;
import com.hardwarestore.erp.payment.dto.CustomerReceiptRequest;
import com.hardwarestore.erp.payment.entity.CustomerPayment;
import com.hardwarestore.erp.payment.repository.CustomerPaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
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
class CustomerPaymentServiceTest {

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private CustomerPaymentRepository paymentRepository;
    @Mock
    private PaymentAllocationRepository allocationRepository;
    @Mock
    private AppUserRepository userRepository;
    @Mock
    private PaymentAccountingService paymentAccountingService;

    private CustomerPaymentService service;

    private final UUID customerId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID idempotencyKey = UUID.randomUUID();

    private Customer customer;
    private AppUser user;

    @BeforeEach
    void setUp() throws Exception {
        service = new CustomerPaymentService(
                customerRepository,
                paymentRepository,
                allocationRepository,
                userRepository,
                paymentAccountingService);

        customer = instantiate(Customer.class);
        setField(customer, "id", customerId);
        setField(customer, "name", "Test Customer");
        setField(customer, "active", true);

        user = instantiate(AppUser.class);
        setField(user, "id", userId);
    }

    @Test
    void recordsCustomerReceipt() {
        when(paymentRepository.findByIdempotencyKey(idempotencyKey))
                .thenReturn(Optional.empty());
        when(customerRepository.findById(customerId))
                .thenReturn(Optional.of(customer));
        when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));
        when(paymentRepository.saveAndFlush(any(CustomerPayment.class)))
                .thenAnswer(invocation -> {
                    CustomerPayment payment = invocation.getArgument(0);
                    setField(payment, "id", UUID.randomUUID());
                    return payment;
                });
        when(allocationRepository.sumAllocatedByPaymentId(any(UUID.class)))
                .thenReturn(new BigDecimal("0.00"));

        var response = service.recordReceipt(
                customerId, request("250.00", null), userId.toString());

        assertEquals(customerId, response.customerId());
        assertEquals("Test Customer", response.customerName());
        assertEquals("RECEIPT", response.paymentType());
        assertEquals(new BigDecimal("250.00"), response.amount());
        assertEquals(new BigDecimal("0.00"), response.allocatedAmount());
        assertEquals(new BigDecimal("250.00"), response.unallocatedAmount());

        verify(paymentRepository).saveAndFlush(any(CustomerPayment.class));
        verify(paymentAccountingService).postCustomerReceipt(
                any(CustomerPayment.class));
    }

    @Test
    void returnsExistingReceiptForMatchingIdempotentRetry() throws Exception {
        CustomerPayment existing = existingPayment("250.00");

        when(paymentRepository.findByIdempotencyKey(idempotencyKey))
                .thenReturn(Optional.of(existing));
        when(allocationRepository.sumAllocatedByPaymentId(existing.getId()))
                .thenReturn(new BigDecimal("0.00"));

        var response = service.recordReceipt(
                customerId, request("250.00", null), userId.toString());

        assertEquals(existing.getId(), response.id());
        verify(paymentRepository, never()).saveAndFlush(any());
        verify(paymentAccountingService, never()).postCustomerReceipt(any());
        verify(customerRepository, never()).findById(any());
    }

    @Test
    void rejectsIdempotencyKeyReusedWithDifferentAmount() throws Exception {
        CustomerPayment existing = existingPayment("250.00");

        when(paymentRepository.findByIdempotencyKey(idempotencyKey))
                .thenReturn(Optional.of(existing));

        assertThrows(
                ResourceConflictException.class,
                () -> service.recordReceipt(
                        customerId, request("300.00", null), userId.toString()));

        verify(paymentRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsIdempotencyKeyUsedByAnotherCustomer() throws Exception {
        CustomerPayment existing = existingPayment("250.00");
        UUID anotherCustomerId = UUID.randomUUID();

        assertNotEquals(customerId, anotherCustomerId);

        when(paymentRepository.findByIdempotencyKey(idempotencyKey))
                .thenReturn(Optional.of(existing));

        assertThrows(
                ResourceConflictException.class,
                () -> service.recordReceipt(
                        anotherCustomerId,
                        request("250.00", null),
                        userId.toString()));

        verify(paymentRepository, never()).saveAndFlush(any());
    }

    private CustomerReceiptRequest request(String amount, Instant receivedAt) {
        return new CustomerReceiptRequest(
                new BigDecimal(amount),
                "UPI",
                "TXN-001",
                receivedAt,
                "Test receipt",
                idempotencyKey);
    }

    private CustomerPayment existingPayment(String amount) throws Exception {
        CustomerPayment payment = instantiate(CustomerPayment.class);
        Instant receivedAt = Instant.parse("2026-12-18T00:00:00Z");

        setField(payment, "id", UUID.randomUUID());
        setField(payment, "customer", customer);
        setField(payment, "paymentType", "RECEIPT");
        setField(payment, "amount", new BigDecimal(amount));
        setField(payment, "paymentMethod", "UPI");
        setField(payment, "transactionReference", "TXN-001");
        setField(payment, "receivedAt", receivedAt);
        setField(payment, "note", "Test receipt");
        setField(payment, "recordedBy", user);
        setField(payment, "idempotencyKey", idempotencyKey);

        return payment;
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
