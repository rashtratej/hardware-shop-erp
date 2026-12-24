package com.hardwarestore.erp.payment.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.payment.dto.*;
import com.hardwarestore.erp.payment.entity.InvoicePayment;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class InvoicePaymentService {
    private final InvoiceRepository invoiceRepository;
    private final InvoicePaymentRepository paymentRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final AppUserRepository userRepository;
    private final CreditNoteApplicationRepository creditNoteApplicationRepository;
    private final PaymentAccountingService paymentAccountingService;

    public InvoicePaymentService(
            InvoiceRepository invoiceRepository,
            InvoicePaymentRepository paymentRepository,
            PaymentAllocationRepository allocationRepository,
            AppUserRepository userRepository,
            CreditNoteApplicationRepository creditNoteApplicationRepository,
            PaymentAccountingService paymentAccountingService) {
        this.invoiceRepository = invoiceRepository;
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.userRepository = userRepository;
        this.creditNoteApplicationRepository = creditNoteApplicationRepository;
        this.paymentAccountingService = paymentAccountingService;
    }

    @Transactional
    public PaymentResponse recordPayment(
            UUID invoiceId, PaymentRequest request, String username) {

        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found: " + invoiceId));

        if (!"ISSUED".equals(invoice.getDocumentStatus())) {
            throw new ResourceConflictException(
                    "Payments can only be recorded against issued invoices");
        }

        BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal paid = paid(invoiceId);
        BigDecimal credited = credited(invoiceId);
        BigDecimal outstanding = invoice.getGrandTotal()
                .subtract(paid)
                .subtract(credited)
                .max(BigDecimal.ZERO);

        if (amount.compareTo(outstanding) > 0) {
            throw new ResourceConflictException(
                    "Payment exceeds outstanding balance: " + outstanding);
        }

        String reference = request.paymentReference() == null
                || request.paymentReference().isBlank()
                ? null : request.paymentReference().trim();

        if (reference != null
                && paymentRepository.existsByInvoiceIdAndPaymentReferenceIgnoreCase(
                        invoiceId, reference)) {
            throw new ResourceConflictException(
                    "Payment reference already exists for this invoice");
        }

        AppUser user = userRepository.findById(UUID.fromString(username))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));

        InvoicePayment payment = InvoicePayment.create(
                invoice, amount, request.paymentMethod(),
                reference,
                request.receivedAt() == null ? Instant.now() : request.receivedAt(),
                user);

        InvoicePayment savedPayment = paymentRepository.saveAndFlush(payment);
        paymentAccountingService.postInvoicePayment(savedPayment);
        return toResponse(savedPayment);
    }

    @Transactional(readOnly = true)
    public InvoiceBalanceResponse getBalance(UUID invoiceId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found: " + invoiceId));

        BigDecimal paid = paid(invoiceId);
        BigDecimal credited = credited(invoiceId);
        BigDecimal total = invoice.getGrandTotal();

        BigDecimal outstanding = total
                .subtract(paid)
                .subtract(credited)
                .max(BigDecimal.ZERO);

        String status = outstanding.signum() == 0 ? "PAID"
                : paid.signum() == 0 && credited.signum() == 0 ? "UNPAID"
                : "PARTIALLY_PAID";

        return new InvoiceBalanceResponse(
                invoiceId,
                invoice.getInvoiceNumber(),
                status,
                total,
                paid,
                credited,
                outstanding
        );
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPayments(UUID invoiceId) {
        if (!invoiceRepository.existsById(invoiceId)) {
            throw new ResourceNotFoundException(
                    "Invoice not found: " + invoiceId);
        }
        return paymentRepository.findByInvoiceIdOrderByReceivedAtAsc(invoiceId)
                .stream().map(this::toResponse).toList();
    }

    private BigDecimal paid(UUID invoiceId) {
        BigDecimal legacyPayments =
                paymentRepository.sumAmountByInvoiceId(invoiceId);
        BigDecimal receiptAllocations =
                allocationRepository.sumAllocatedByInvoiceId(invoiceId);

        return legacyPayments.add(receiptAllocations)
                .setScale(2, RoundingMode.HALF_UP);
    }
    private BigDecimal credited(UUID invoiceId) {
        return creditNoteApplicationRepository
                .sumAppliedByInvoiceId(invoiceId)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private PaymentResponse toResponse(InvoicePayment p) {
        return new PaymentResponse(
                p.getId(), p.getInvoice().getId(),
                p.getInvoice().getInvoiceNumber(), p.getAmount(),
                p.getPaymentMethod(), p.getPaymentReference(),
                p.getReceivedAt(), p.getReceivedBy().getId());
    }
}
