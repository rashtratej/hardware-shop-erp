package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.payables.dto.SupplierBillBalanceResponse;
import com.hardwarestore.erp.payables.dto.SupplierBillPaymentRequest;
import com.hardwarestore.erp.payables.dto.SupplierBillPaymentResponse;
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierBillPayment;
import com.hardwarestore.erp.payables.repository.SupplierBillPaymentRepository;
import com.hardwarestore.erp.payables.repository.SupplierBillRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class SupplierBillPaymentService {

    private final SupplierBillRepository billRepository;
    private final SupplierBillPaymentRepository paymentRepository;
    private final AppUserRepository userRepository;

    public SupplierBillPaymentService(
            SupplierBillRepository billRepository,
            SupplierBillPaymentRepository paymentRepository,
            AppUserRepository userRepository) {
        this.billRepository = billRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public SupplierBillPaymentResponse recordPayment(
            UUID billId,
            SupplierBillPaymentRequest request,
            String username) {

        SupplierBill bill = billRepository.findByIdForUpdate(billId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier bill not found: " + billId));

        if (!"ISSUED".equals(bill.getStatus())) {
            throw new ResourceConflictException(
                    "Payments can only be recorded against issued supplier bills");
        }

        BigDecimal amount = request.amount()
                .setScale(2, RoundingMode.UNNECESSARY);

        BigDecimal paid = paid(billId);
        BigDecimal outstanding = bill.getGrandTotal().subtract(paid);

        if (amount.compareTo(outstanding) > 0) {
            throw new ResourceConflictException(
                    "Payment exceeds outstanding balance: " + outstanding);
        }

        String reference = request.paymentReference() == null
                || request.paymentReference().isBlank()
                ? null : request.paymentReference().trim();

        if (reference != null
                && paymentRepository
                .existsBySupplierBillIdAndPaymentReferenceIgnoreCase(
                        billId, reference)) {
            throw new ResourceConflictException(
                    "Payment reference already exists for this supplier bill");
        }

        AppUser user = userRepository.findById(UUID.fromString(username))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));

        SupplierBillPayment payment = SupplierBillPayment.create(
                bill,
                amount,
                request.paymentMethod(),
                reference,
                request.paidAt() == null ? Instant.now() : request.paidAt(),
                user);

        return toResponse(paymentRepository.saveAndFlush(payment));
    }

    @Transactional(readOnly = true)
    public SupplierBillBalanceResponse getBalance(UUID billId) {
        SupplierBill bill = billRepository.findById(billId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier bill not found: " + billId));

        BigDecimal paid = paid(billId);
        BigDecimal total = bill.getGrandTotal();
        BigDecimal outstanding = total.subtract(paid);

        String paymentStatus = paid.signum() == 0 ? "UNPAID"
                : outstanding.signum() == 0 ? "PAID" : "PARTIALLY_PAID";

        return new SupplierBillBalanceResponse(
                bill.getId(),
                bill.getSupplier().getId(),
                bill.getSupplier().getName(),
                bill.getSupplierInvoiceNumber(),
                bill.getBillDate(),
                bill.getDueDate(),
                bill.getStatus(),
                paymentStatus,
                total,
                paid,
                outstanding);
    }

    @Transactional(readOnly = true)
    public List<SupplierBillPaymentResponse> getPayments(UUID billId) {
        if (!billRepository.existsById(billId)) {
            throw new ResourceNotFoundException(
                    "Supplier bill not found: " + billId);
        }

        return paymentRepository
                .findBySupplierBillIdOrderByPaidAtAsc(billId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private BigDecimal paid(UUID billId) {
        return paymentRepository.sumAmountBySupplierBillId(billId)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private SupplierBillPaymentResponse toResponse(
            SupplierBillPayment payment) {
        return new SupplierBillPaymentResponse(
                payment.getId(),
                payment.getSupplierBill().getId(),
                payment.getSupplierBill().getSupplierInvoiceNumber(),
                payment.getAmount(),
                payment.getPaymentMethod(),
                payment.getPaymentReference(),
                payment.getPaidAt(),
                payment.getRecordedBy().getId());
    }
}
