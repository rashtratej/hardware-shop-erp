package com.hardwarestore.erp.payment.service;

import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.payment.dto.PaymentAllocationRequest;
import com.hardwarestore.erp.payment.dto.PaymentAllocationResponse;
import com.hardwarestore.erp.payment.entity.CustomerPayment;
import com.hardwarestore.erp.payment.entity.PaymentAllocation;
import com.hardwarestore.erp.payment.repository.CustomerPaymentRepository;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PaymentAllocationService {

    private final CustomerPaymentRepository paymentRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoicePaymentRepository invoicePaymentRepository;
    private final CreditNoteApplicationRepository creditNoteApplicationRepository;
    private final PaymentAccountingService paymentAccountingService;

    public PaymentAllocationService(
            CustomerPaymentRepository paymentRepository,
            PaymentAllocationRepository allocationRepository,
            InvoiceRepository invoiceRepository,
            InvoicePaymentRepository invoicePaymentRepository,
            CreditNoteApplicationRepository creditNoteApplicationRepository,
            PaymentAccountingService paymentAccountingService
    ) {
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.invoiceRepository = invoiceRepository;
        this.invoicePaymentRepository = invoicePaymentRepository;
        this.creditNoteApplicationRepository = creditNoteApplicationRepository;
        this.paymentAccountingService = paymentAccountingService;
    }

    @Transactional
    public List<PaymentAllocationResponse> allocate(
            UUID paymentId,
            PaymentAllocationRequest request
    ) {
        // Serialize allocations against the same receipt.
        CustomerPayment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer receipt not found: " + paymentId));

        if (!"RECEIPT".equals(payment.getPaymentType())) {
            throw new ResourceConflictException(
                    "Only customer receipts can be allocated");
        }

        List<PaymentAllocationRequest.AllocationLine> lines =
                request.allocations();

        Set<UUID> invoiceIds = new HashSet<>();
        for (PaymentAllocationRequest.AllocationLine line : lines) {
            if (!invoiceIds.add(line.invoiceId())) {
                throw new ResourceConflictException(
                        "An invoice can only appear once in an allocation request");
            }
        }

        // Sort IDs before locking to reduce deadlock risk.
        List<UUID> sortedInvoiceIds = invoiceIds.stream()
                .sorted()
                .toList();

        List<Invoice> lockedInvoices =
                invoiceRepository.findAllByIdForUpdate(sortedInvoiceIds);

        Map<UUID, Invoice> invoicesById = lockedInvoices.stream()
                .collect(Collectors.toMap(Invoice::getId, Function.identity()));

        if (invoicesById.size() != sortedInvoiceIds.size()) {
            throw new ResourceNotFoundException(
                    "One or more invoices were not found");
        }

        BigDecimal receiptAmount = money(payment.getAmount());
        BigDecimal alreadyAllocated =
                money(allocationRepository.sumAllocatedByPaymentId(paymentId));
        BigDecimal receiptAvailable = receiptAmount.subtract(alreadyAllocated);

        BigDecimal requestedTotal = BigDecimal.ZERO.setScale(2);

        // Validate every allocation before inserting any rows.
        for (PaymentAllocationRequest.AllocationLine line : lines) {
            BigDecimal amount = money(line.amount());
            Invoice invoice = invoicesById.get(line.invoiceId());

            if (!"ISSUED".equals(invoice.getDocumentStatus())) {
                throw new ResourceConflictException(
                        "Invoice " + invoice.getInvoiceNumber()
                                + " is not issued");
            }

            if (!invoice.getCustomer().getId()
                    .equals(payment.getCustomer().getId())) {
                throw new ResourceConflictException(
                        "Invoice " + invoice.getInvoiceNumber()
                                + " does not belong to the receipt customer");
            }

            if (allocationRepository.existsByPaymentIdAndInvoiceId(
                    paymentId, invoice.getId())) {
                throw new ResourceConflictException(
                        "This receipt already has an allocation for invoice "
                                + invoice.getInvoiceNumber());
            }

            BigDecimal legacyPaid = money(
                    invoicePaymentRepository.sumAmountByInvoiceId(invoice.getId()));

            BigDecimal previouslyAllocated = money(
                    allocationRepository.sumAllocatedByInvoiceId(invoice.getId()));

            BigDecimal previouslyCredited = money(
                    creditNoteApplicationRepository.sumAppliedByInvoiceId(invoice.getId()));

            BigDecimal outstanding = money(invoice.getGrandTotal())
                    .subtract(legacyPaid)
                    .subtract(previouslyAllocated)
                    .subtract(previouslyCredited)
                    .max(BigDecimal.ZERO);

            if (amount.compareTo(outstanding) > 0) {
                throw new ResourceConflictException(
                        "Allocation exceeds outstanding balance for invoice "
                                + invoice.getInvoiceNumber()
                                + ". Outstanding: " + outstanding);
            }

            requestedTotal = requestedTotal.add(amount);
        }

        if (requestedTotal.compareTo(receiptAvailable) > 0) {
            throw new ResourceConflictException(
                    "Allocation exceeds unallocated receipt balance. Available: "
                            + receiptAvailable);
        }

        List<PaymentAllocation> allocations = new ArrayList<>();

        for (PaymentAllocationRequest.AllocationLine line : lines) {
            Invoice invoice = invoicesById.get(line.invoiceId());

            allocations.add(PaymentAllocation.create(
                    payment,
                    invoice,
                    payment.getCustomer(),
                    money(line.amount())
            ));
        }

        List<PaymentAllocation> savedAllocations =
                allocationRepository.saveAllAndFlush(allocations);

        for (PaymentAllocation allocation : savedAllocations) {
            paymentAccountingService.postReceiptAllocation(allocation);
        }

        return savedAllocations.stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentAllocationResponse> getAllocations(UUID paymentId) {
        if (!paymentRepository.existsById(paymentId)) {
            throw new ResourceNotFoundException(
                    "Customer receipt not found: " + paymentId);
        }

        return allocationRepository
                .findByPaymentIdOrderByCreatedAtAsc(paymentId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private PaymentAllocationResponse toResponse(PaymentAllocation allocation) {
        return new PaymentAllocationResponse(
                allocation.getId(),
                allocation.getPayment().getId(),
                allocation.getInvoice().getId(),
                allocation.getInvoice().getInvoiceNumber(),
                money(allocation.getAmount()),
                allocation.getCreatedAt()
        );
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }
}
