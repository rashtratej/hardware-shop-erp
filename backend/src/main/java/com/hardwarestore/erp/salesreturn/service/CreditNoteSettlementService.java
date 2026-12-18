package com.hardwarestore.erp.salesreturn.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.payment.entity.CustomerPayment;
import com.hardwarestore.erp.payment.repository.CustomerPaymentRepository;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteApplicationRequest;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteBalanceResponse;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteRefundRequest;
import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import com.hardwarestore.erp.salesreturn.entity.CreditNoteApplication;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Service
public class CreditNoteSettlementService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final CreditNoteRepository creditNoteRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoicePaymentRepository invoicePaymentRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final CreditNoteApplicationRepository applicationRepository;
    private final CustomerPaymentRepository customerPaymentRepository;
    private final AppUserRepository userRepository;

    public CreditNoteSettlementService(
            CreditNoteRepository creditNoteRepository,
            InvoiceRepository invoiceRepository,
            InvoicePaymentRepository invoicePaymentRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            CreditNoteApplicationRepository applicationRepository,
            CustomerPaymentRepository customerPaymentRepository,
            AppUserRepository userRepository
    ) {
        this.creditNoteRepository = creditNoteRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoicePaymentRepository = invoicePaymentRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.applicationRepository = applicationRepository;
        this.customerPaymentRepository = customerPaymentRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public CreditNoteBalanceResponse applyCredit(
            UUID creditNoteId,
            CreditNoteApplicationRequest request,
            String username
    ) {
        // Lock credit note first. All applications and refunds use this order.
        CreditNote creditNote = creditNoteRepository
                .findByIdForUpdate(creditNoteId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Credit note not found: " + creditNoteId));

        requireIssued(creditNote);

        CreditNoteApplication existing = applicationRepository
                .findByIdempotencyKey(request.idempotencyKey())
                .orElse(null);

        if (existing != null) {
            boolean sameRequest =
                    existing.getCreditNote().getId().equals(creditNoteId)
                            && existing.getInvoice().getId().equals(request.invoiceId())
                            && existing.getAmount().compareTo(request.amount()) == 0;

            if (!sameRequest) {
                throw new ResourceConflictException(
                        "Idempotency key has already been used with different application details");
            }

            return toBalance(creditNote);
        }

        Invoice invoice = invoiceRepository
                .findByIdForUpdate(request.invoiceId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found: " + request.invoiceId()));

        if (!"ISSUED".equals(invoice.getDocumentStatus())) {
            throw new ResourceConflictException(
                    "Credit can only be applied to an issued invoice");
        }

        if (!invoice.getCustomer().getId()
                .equals(creditNote.getCustomer().getId())) {
            throw new ResourceConflictException(
                    "Credit note and invoice must belong to the same customer");
        }

        BigDecimal amount = money(request.amount());

        BigDecimal cashPaid = money(
                invoicePaymentRepository.sumAmountByInvoiceId(invoice.getId()))
                .add(money(
                        paymentAllocationRepository
                                .sumAllocatedByInvoiceId(invoice.getId())));

        BigDecimal alreadyCredited = money(
                applicationRepository.sumAppliedByInvoiceId(invoice.getId()));

        BigDecimal invoiceOutstanding = money(invoice.getGrandTotal())
                .subtract(cashPaid)
                .subtract(alreadyCredited)
                .max(ZERO);

        if (amount.compareTo(invoiceOutstanding) > 0) {
            throw new ResourceConflictException(
                    "Application exceeds invoice outstanding balance: "
                            + invoiceOutstanding);
        }

        BigDecimal availableCredit = remainingCredit(creditNote);

        if (amount.compareTo(availableCredit) > 0) {
            throw new ResourceConflictException(
                    "Application exceeds available credit note balance: "
                            + availableCredit);
        }

        AppUser user = getUser(username);

        applicationRepository.saveAndFlush(
                CreditNoteApplication.create(
                        creditNote,
                        invoice,
                        amount,
                        user,
                        request.idempotencyKey()));

        return toBalance(creditNote);
    }

    @Transactional
    public CreditNoteBalanceResponse refund(
            UUID creditNoteId,
            CreditNoteRefundRequest request,
            String username
    ) {
        // Lock credit note before checking or creating a refund.
        CreditNote creditNote = creditNoteRepository
                .findByIdForUpdate(creditNoteId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Credit note not found: " + creditNoteId));

        requireIssued(creditNote);

        CustomerPayment existing = customerPaymentRepository
                .findByIdempotencyKey(request.idempotencyKey())
                .orElse(null);

        if (existing != null) {
            boolean sameRequest =
                    existing.getCreditNote() != null
                            && existing.getCreditNote().getId().equals(creditNoteId)
                            && "REFUND".equals(existing.getPaymentType())
                            && existing.getAmount().compareTo(request.amount()) == 0
                            && existing.getPaymentMethod().equals(request.paymentMethod())
                            && Objects.equals(
                            existing.getTransactionReference(),
                            normalize(request.transactionReference()))
                            && Objects.equals(
                            existing.getNote(),
                            normalize(request.note()))
                            && (request.refundedAt() == null
                            || existing.getReceivedAt().equals(request.refundedAt()));

            if (!sameRequest) {
                throw new ResourceConflictException(
                        "Idempotency key has already been used with different refund details");
            }

            return toBalance(creditNote);
        }

        BigDecimal amount = money(request.amount());
        BigDecimal availableCredit = remainingCredit(creditNote);

        if (amount.compareTo(availableCredit) > 0) {
            throw new ResourceConflictException(
                    "Refund exceeds available credit note balance: "
                            + availableCredit);
        }

        AppUser user = getUser(username);

        CustomerPayment refund = CustomerPayment.createRefund(
                creditNote,
                amount,
                request.paymentMethod(),
                normalize(request.transactionReference()),
                request.refundedAt() == null
                        ? Instant.now() : request.refundedAt(),
                normalize(request.note()),
                user,
                request.idempotencyKey());

        customerPaymentRepository.saveAndFlush(refund);

        return toBalance(creditNote);
    }

    @Transactional(readOnly = true)
    public CreditNoteBalanceResponse getBalance(UUID creditNoteId) {
        CreditNote creditNote = creditNoteRepository.findById(creditNoteId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Credit note not found: " + creditNoteId));

        return toBalance(creditNote);
    }

    private BigDecimal remainingCredit(CreditNote creditNote) {
        BigDecimal applied = money(
                applicationRepository.sumAppliedByCreditNoteId(
                        creditNote.getId()));

        BigDecimal refunded = money(
                customerPaymentRepository.sumRefundsByCreditNoteId(
                        creditNote.getId()));

        return money(creditNote.getGrandTotal())
                .subtract(applied)
                .subtract(refunded)
                .max(ZERO);
    }

    private CreditNoteBalanceResponse toBalance(CreditNote creditNote) {
        BigDecimal applied = money(
                applicationRepository.sumAppliedByCreditNoteId(
                        creditNote.getId()));

        BigDecimal refunded = money(
                customerPaymentRepository.sumRefundsByCreditNoteId(
                        creditNote.getId()));

        BigDecimal total = money(creditNote.getGrandTotal());

        BigDecimal remaining = total
                .subtract(applied)
                .subtract(refunded)
                .max(ZERO);

        return new CreditNoteBalanceResponse(
                creditNote.getId(),
                creditNote.getCreditNoteNumber(),
                creditNote.getCustomer().getId(),
                total,
                applied,
                refunded,
                remaining
        );
    }

    private void requireIssued(CreditNote creditNote) {
        if (!"ISSUED".equals(creditNote.getStatus())) {
            throw new ResourceConflictException(
                    "Only issued credit notes can be settled");
        }
    }

    private AppUser getUser(String username) {
        return userRepository.findById(UUID.fromString(username))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));
    }

    private BigDecimal money(BigDecimal value) {
        return value == null
                ? ZERO
                : value.setScale(2, RoundingMode.HALF_UP);
    }

    private String normalize(String value) {
        return value == null || value.isBlank()
                ? null : value.trim();
    }
}