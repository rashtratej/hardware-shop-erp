package com.hardwarestore.erp.payment.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.customer.repository.CustomerRepository;
import com.hardwarestore.erp.payment.dto.CustomerReceiptRequest;
import com.hardwarestore.erp.payment.dto.CustomerReceiptResponse;
import com.hardwarestore.erp.payment.entity.CustomerPayment;
import com.hardwarestore.erp.payment.repository.CustomerPaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class CustomerPaymentService {

    private final CustomerRepository customerRepository;
    private final CustomerPaymentRepository paymentRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final AppUserRepository userRepository;
    private final PaymentAccountingService paymentAccountingService;

    public CustomerPaymentService(
            CustomerRepository customerRepository,
            CustomerPaymentRepository paymentRepository,
            PaymentAllocationRepository allocationRepository,
            AppUserRepository userRepository,
            PaymentAccountingService paymentAccountingService
    ) {
        this.customerRepository = customerRepository;
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.userRepository = userRepository;
        this.paymentAccountingService = paymentAccountingService;
    }

    @Transactional
    public CustomerReceiptResponse recordReceipt(
            UUID customerId,
            CustomerReceiptRequest request,
            String username
    ) {
        CustomerPayment existing = paymentRepository
                .findByIdempotencyKey(request.idempotencyKey())
                .orElse(null);

        if (existing != null) {
            boolean sameRequest =
                    existing.getCustomer().getId().equals(customerId)
                    && existing.getPaymentType().equals("RECEIPT")
                    && existing.getAmount().compareTo(request.amount()) == 0
                    && existing.getPaymentMethod().equals(request.paymentMethod())
                    && java.util.Objects.equals(
                            existing.getTransactionReference(),
                            normalize(request.transactionReference()))
                    && java.util.Objects.equals(
                            existing.getNote(), normalize(request.note()))
                    && (request.receivedAt() == null
                            || existing.getReceivedAt().equals(request.receivedAt()));

            if (!sameRequest) {
                throw new ResourceConflictException(
                        "Idempotency key has already been used with different receipt details");
            }
            return toResponse(existing);
        }

        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer not found: " + customerId));

        if (!customer.isActive()) {
            throw new ResourceConflictException(
                    "Cannot record a receipt for an inactive customer");
        }

        BigDecimal amount = normalizeAmount(request.amount());

        AppUser user = userRepository.findById(UUID.fromString(username))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));

        String reference = normalize(request.transactionReference());
        String note = normalize(request.note());

        CustomerPayment payment = CustomerPayment.createReceipt(
                customer,
                amount,
                request.paymentMethod(),
                reference,
                request.receivedAt() == null
                        ? Instant.now() : request.receivedAt(),
                note,
                user,
                request.idempotencyKey()
        );

        payment = paymentRepository.saveAndFlush(payment);
        paymentAccountingService.postCustomerReceipt(payment);

        return toResponse(payment);
    }

    @Transactional(readOnly = true)
    public List<CustomerReceiptResponse> getCustomerReceipts(
            UUID customerId
    ) {
        if (!customerRepository.existsById(customerId)) {
            throw new ResourceNotFoundException(
                    "Customer not found: " + customerId);
        }

        return paymentRepository
                .findByCustomerIdOrderByReceivedAtDesc(customerId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CustomerReceiptResponse getReceipt(UUID paymentId) {
        CustomerPayment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer receipt not found: " + paymentId));

        return toResponse(payment);
    }

    private CustomerReceiptResponse toResponse(CustomerPayment payment) {
        BigDecimal amount = normalizeAmount(payment.getAmount());

        BigDecimal allocated = BigDecimal.ZERO.setScale(2);
        BigDecimal unallocated = BigDecimal.ZERO.setScale(2);

        if ("RECEIPT".equals(payment.getPaymentType())) {
            allocated = normalizeAmount(
                    allocationRepository.sumAllocatedByPaymentId(payment.getId()));

            unallocated = amount.subtract(allocated);
        }

        return new CustomerReceiptResponse(
                payment.getId(),
                payment.getCustomer().getId(),
                payment.getCustomer().getName(),
                payment.getPaymentType(),
                amount,
                allocated,
                unallocated,
                payment.getPaymentMethod(),
                payment.getTransactionReference(),
                payment.getReceivedAt(),
                payment.getNote(),
                payment.getRecordedBy().getId()
        );
    }

    private BigDecimal normalizeAmount(BigDecimal value) {
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private String normalize(String value) {
        return value == null || value.isBlank()
                ? null : value.trim();
    }
}
