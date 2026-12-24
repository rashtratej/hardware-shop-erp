package com.hardwarestore.erp.salesreturn.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.entity.InvoiceLine;
import com.hardwarestore.erp.invoice.repository.InvoiceLineRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.salesreturn.dto.SalesReturnRequest;
import com.hardwarestore.erp.salesreturn.entity.CreditNoteLine;
import com.hardwarestore.erp.salesreturn.entity.CreditNoteApplication;
import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import com.hardwarestore.erp.salesreturn.dto.SalesReturnResponse;
import com.hardwarestore.erp.salesreturn.entity.SalesReturn;
import com.hardwarestore.erp.salesreturn.entity.SalesReturnLine;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteLineRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import com.hardwarestore.erp.salesreturn.repository.SalesReturnLineRepository;
import com.hardwarestore.erp.salesreturn.repository.SalesReturnRepository;
import com.hardwarestore.erp.salesreturn.service.CreditNoteAccountingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SalesReturnService {

    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final InvoiceRepository invoiceRepository;
    private final InvoiceLineRepository invoiceLineRepository;
    private final SalesReturnRepository salesReturnRepository;
    private final SalesReturnLineRepository salesReturnLineRepository;
    private final SalesReturnNumberService numberService;
    private final AppUserRepository userRepository;
    private final InventoryService inventoryService;
    private final InvoicePaymentRepository invoicePaymentRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final CreditNoteRepository creditNoteRepository;
    private final CreditNoteLineRepository creditNoteLineRepository;
    private final CreditNoteApplicationRepository creditNoteApplicationRepository;
    private final CreditNoteAccountingService creditNoteAccountingService;

    public SalesReturnService(
            InvoiceRepository invoiceRepository,
            InvoiceLineRepository invoiceLineRepository,
            SalesReturnRepository salesReturnRepository,
            SalesReturnLineRepository salesReturnLineRepository,
            SalesReturnNumberService numberService,
            AppUserRepository userRepository,
            InventoryService inventoryService,
            InvoicePaymentRepository invoicePaymentRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            CreditNoteRepository creditNoteRepository,
            CreditNoteLineRepository creditNoteLineRepository,
            CreditNoteApplicationRepository creditNoteApplicationRepository,
            CreditNoteAccountingService creditNoteAccountingService
    ) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceLineRepository = invoiceLineRepository;
        this.salesReturnRepository = salesReturnRepository;
        this.salesReturnLineRepository = salesReturnLineRepository;
        this.numberService = numberService;
        this.userRepository = userRepository;
        this.inventoryService = inventoryService;
        this.invoicePaymentRepository = invoicePaymentRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.creditNoteRepository = creditNoteRepository;
        this.creditNoteLineRepository = creditNoteLineRepository;
        this.creditNoteApplicationRepository = creditNoteApplicationRepository;
        this.creditNoteAccountingService = creditNoteAccountingService;
    }

    @Transactional(readOnly = true)
    public List<SalesReturnResponse> getSalesReturns() {
        List<SalesReturn> returns =
                salesReturnRepository.findAllByOrderByCreatedAtAsc();

        Map<UUID, BigDecimal> previouslyReturned = new java.util.HashMap<>();
        List<SalesReturnResponse> responses = new ArrayList<>();

        for (SalesReturn salesReturn : returns) {
            List<SalesReturnLine> lines =
                    salesReturnLineRepository.findBySalesReturnIdOrderByCreatedAtAsc(
                            salesReturn.getId());

            responses.add(toResponse(
                    salesReturn,
                    lines,
                    new java.util.HashMap<>(previouslyReturned)));

            if ("APPROVED".equals(salesReturn.getStatus())) {
                for (SalesReturnLine line : lines) {
                    previouslyReturned.merge(
                            line.getInvoiceLine().getId(),
                            line.getQuantity(),
                            BigDecimal::add);
                }
            }
        }

        responses.sort((a, b) -> b.createdAt().compareTo(a.createdAt()));
        return responses;
    }

    @Transactional(readOnly = true)
    public SalesReturnResponse getSalesReturn(UUID salesReturnId) {
        return getSalesReturns().stream()
                .filter(item -> item.id().equals(salesReturnId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Sales return not found: " + salesReturnId));
    }

    @Transactional
    public SalesReturnResponse createDraft(
            SalesReturnRequest request,
            String username
    ) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(request.invoiceId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found: " + request.invoiceId()));

        if (!"ISSUED".equals(invoice.getDocumentStatus())) {
            throw new ResourceConflictException(
                    "Sales returns can only be created against issued invoices");
        }

        LocalDate today = LocalDate.now(INDIA_ZONE);
        LocalDate invoiceDate = invoice.getInvoiceDate()
                .atZone(INDIA_ZONE)
                .toLocalDate();

        if (request.returnDate().isAfter(today)) {
            throw new ResourceConflictException(
                    "Return date cannot be in the future");
        }

        if (request.returnDate().isBefore(invoiceDate)) {
            throw new ResourceConflictException(
                    "Return date cannot be before the invoice date");
        }

        Set<UUID> lineIds = new HashSet<>();
        for (SalesReturnRequest.ReturnLineRequest line : request.lines()) {
            if (!lineIds.add(line.invoiceLineId())) {
                throw new ResourceConflictException(
                        "An invoice line can only appear once in a return");
            }
        }

        List<UUID> sortedIds = lineIds.stream().sorted().toList();

        List<InvoiceLine> invoiceLines =
                invoiceLineRepository.findByIdInAndInvoiceId(
                        sortedIds,
                        invoice.getId());

        Map<UUID, InvoiceLine> linesById = invoiceLines.stream()
                .collect(Collectors.toMap(
                        InvoiceLine::getId,
                        Function.identity()));

        if (linesById.size() != sortedIds.size()) {
            throw new ResourceConflictException(
                    "One or more invoice lines do not belong to this invoice");
        }

        Map<UUID, BigDecimal> previouslyReturned = sortedIds.stream()
                .collect(Collectors.toMap(
                        Function.identity(),
                        id -> quantity(
                                salesReturnLineRepository
                                        .sumApprovedQuantityByInvoiceLineId(id)
                        )
                ));

        AppUser user = userRepository.findById(UUID.fromString(username))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));

        SalesReturnNumberService.NumberedDocument number =
                numberService.nextSalesReturn(request.returnDate());

        SalesReturn salesReturn = SalesReturn.create(
                number.documentNumber(),
                invoice,
                request.reason().trim(),
                request.returnDate(),
                user
        );

        salesReturn = salesReturnRepository.saveAndFlush(salesReturn);

        BigDecimal subtotal = ZERO;
        BigDecimal discountTotal = ZERO;
        BigDecimal taxableTotal = ZERO;
        BigDecimal cgstTotal = ZERO;
        BigDecimal sgstTotal = ZERO;
        BigDecimal igstTotal = ZERO;
        BigDecimal grandTotal = ZERO;

        List<SalesReturnLine> returnLines = new ArrayList<>();

        for (SalesReturnRequest.ReturnLineRequest requestLine : request.lines()) {
            InvoiceLine invoiceLine = linesById.get(requestLine.invoiceLineId());

            BigDecimal quantity = requestLine.quantity()
                    .setScale(3, RoundingMode.UNNECESSARY);

            BigDecimal alreadyReturned = previouslyReturned.get(invoiceLine.getId());

            BigDecimal cumulativeQuantity = alreadyReturned.add(quantity);

            if (cumulativeQuantity.compareTo(invoiceLine.getQuantity()) > 0) {
                throw new ResourceConflictException(
                        "Return quantity exceeds the remaining invoiced quantity for "
                                + invoiceLine.getProductNameSnapshot()
                                + ". Original: " + invoiceLine.getQuantity()
                                + ", already approved: " + alreadyReturned
                                + ", requested: " + quantity);
            }

            BigDecimal discount = cumulativeAmount(
                    invoiceLine.getDiscountAmount(),
                    cumulativeQuantity,
                    invoiceLine.getQuantity()
            ).subtract(cumulativeAmount(
                    invoiceLine.getDiscountAmount(),
                    alreadyReturned,
                    invoiceLine.getQuantity()
            ));

            BigDecimal taxable = cumulativeAmount(
                    invoiceLine.getTaxableValue(),
                    cumulativeQuantity,
                    invoiceLine.getQuantity()
            ).subtract(cumulativeAmount(
                    invoiceLine.getTaxableValue(),
                    alreadyReturned,
                    invoiceLine.getQuantity()
            ));

            BigDecimal cgst = cumulativeAmount(
                    invoiceLine.getCgstAmount(),
                    cumulativeQuantity,
                    invoiceLine.getQuantity()
            ).subtract(cumulativeAmount(
                    invoiceLine.getCgstAmount(),
                    alreadyReturned,
                    invoiceLine.getQuantity()
            ));

            BigDecimal sgst = cumulativeAmount(
                    invoiceLine.getSgstAmount(),
                    cumulativeQuantity,
                    invoiceLine.getQuantity()
            ).subtract(cumulativeAmount(
                    invoiceLine.getSgstAmount(),
                    alreadyReturned,
                    invoiceLine.getQuantity()
            ));

            BigDecimal igst = cumulativeAmount(
                    invoiceLine.getIgstAmount(),
                    cumulativeQuantity,
                    invoiceLine.getQuantity()
            ).subtract(cumulativeAmount(
                    invoiceLine.getIgstAmount(),
                    alreadyReturned,
                    invoiceLine.getQuantity()
            ));

            BigDecimal lineTotal = cumulativeAmount(
                    invoiceLine.getLineTotal(),
                    cumulativeQuantity,
                    invoiceLine.getQuantity()
            ).subtract(cumulativeAmount(
                    invoiceLine.getLineTotal(),
                    alreadyReturned,
                    invoiceLine.getQuantity()
            ));

            BigDecimal lineSubtotal = cumulativeAmount(
                    invoiceLine.getUnitSalePrice().multiply(invoiceLine.getQuantity()),
                    cumulativeQuantity,
                    invoiceLine.getQuantity()
            ).subtract(cumulativeAmount(
                    invoiceLine.getUnitSalePrice().multiply(invoiceLine.getQuantity()),
                    alreadyReturned,
                    invoiceLine.getQuantity()
            ));

            SalesReturnLine returnLine = SalesReturnLine.create(
                    salesReturn,
                    invoiceLine,
                    quantity,
                    requestLine.disposition(),
                    discount,
                    taxable,
                    cgst,
                    sgst,
                    igst,
                    lineTotal
            );

            returnLines.add(returnLine);

            subtotal = subtotal.add(lineSubtotal);
            discountTotal = discountTotal.add(discount);
            taxableTotal = taxableTotal.add(taxable);
            cgstTotal = cgstTotal.add(cgst);
            sgstTotal = sgstTotal.add(sgst);
            igstTotal = igstTotal.add(igst);
            grandTotal = grandTotal.add(lineTotal);
        }

        salesReturn.updateTotals(
                money(subtotal),
                money(discountTotal),
                money(taxableTotal),
                money(cgstTotal),
                money(sgstTotal),
                money(igstTotal),
                money(grandTotal)
        );

        salesReturnLineRepository.saveAllAndFlush(returnLines);

        return toResponse(salesReturn, returnLines, previouslyReturned);
    }


    @Transactional
    public SalesReturnResponse approve(UUID salesReturnId, String username) {
        // Read the invoice ID first, then acquire locks in invoice -> return order.
        SalesReturn initial = salesReturnRepository.findById(salesReturnId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Sales return not found: " + salesReturnId));

        UUID invoiceId = initial.getInvoice().getId();

        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found: " + invoiceId));

        SalesReturn salesReturn = salesReturnRepository.findByIdForUpdate(salesReturnId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Sales return not found: " + salesReturnId));

        if (!"DRAFT".equals(salesReturn.getStatus())) {
            throw new ResourceConflictException(
                    "Only draft sales returns can be approved");
        }

        if (!"ISSUED".equals(invoice.getDocumentStatus())) {
            throw new ResourceConflictException(
                    "Sales returns can only be approved against issued invoices");
        }

        AppUser user = userRepository.findById(UUID.fromString(username))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));

        List<SalesReturnLine> lines =
                salesReturnLineRepository.findBySalesReturnIdOrderByCreatedAtAsc(
                        salesReturnId);

        if (lines.isEmpty()) {
            throw new ResourceConflictException(
                    "Cannot approve a sales return without lines");
        }

        BigDecimal subtotal = ZERO;
        BigDecimal discountTotal = ZERO;
        BigDecimal taxableTotal = ZERO;
        BigDecimal cgstTotal = ZERO;
        BigDecimal sgstTotal = ZERO;
        BigDecimal igstTotal = ZERO;
        BigDecimal grandTotal = ZERO;

        Map<UUID, BigDecimal> previouslyReturned = new java.util.HashMap<>();

        for (SalesReturnLine line : lines) {
            InvoiceLine original = line.getInvoiceLine();

            BigDecimal alreadyApproved = quantity(
                    salesReturnLineRepository.sumApprovedQuantityByInvoiceLineId(
                            original.getId()));

            BigDecimal cumulativeQuantity = alreadyApproved.add(line.getQuantity());

            if (cumulativeQuantity.compareTo(original.getQuantity()) > 0) {
                throw new ResourceConflictException(
                        "Return quantity exceeds the remaining invoiced quantity for "
                                + original.getProductNameSnapshot());
            }

            BigDecimal discount = proratedDelta(
                    original.getDiscountAmount(), cumulativeQuantity,
                    alreadyApproved, original.getQuantity());

            BigDecimal taxable = proratedDelta(
                    original.getTaxableValue(), cumulativeQuantity,
                    alreadyApproved, original.getQuantity());

            BigDecimal cgst = proratedDelta(
                    original.getCgstAmount(), cumulativeQuantity,
                    alreadyApproved, original.getQuantity());

            BigDecimal sgst = proratedDelta(
                    original.getSgstAmount(), cumulativeQuantity,
                    alreadyApproved, original.getQuantity());

            BigDecimal igst = proratedDelta(
                    original.getIgstAmount(), cumulativeQuantity,
                    alreadyApproved, original.getQuantity());

            BigDecimal lineTotal = proratedDelta(
                    original.getLineTotal(), cumulativeQuantity,
                    alreadyApproved, original.getQuantity());

            BigDecimal originalGross = original.getUnitSalePrice()
                    .multiply(original.getQuantity());

            BigDecimal lineSubtotal = proratedDelta(
                    originalGross, cumulativeQuantity,
                    alreadyApproved, original.getQuantity());

            line.updateAmounts(
                    discount, taxable, cgst, sgst, igst, lineTotal);

            previouslyReturned.put(original.getId(), alreadyApproved);

            subtotal = subtotal.add(lineSubtotal);
            discountTotal = discountTotal.add(discount);
            taxableTotal = taxableTotal.add(taxable);
            cgstTotal = cgstTotal.add(cgst);
            sgstTotal = sgstTotal.add(sgst);
            igstTotal = igstTotal.add(igst);
            grandTotal = grandTotal.add(lineTotal);
        }

        salesReturn.updateTotals(
                money(subtotal),
                money(discountTotal),
                money(taxableTotal),
                money(cgstTotal),
                money(sgstTotal),
                money(igstTotal),
                money(grandTotal));

        LocalDate issueDate = LocalDate.now(INDIA_ZONE);
        SalesReturnNumberService.NumberedDocument number =
                numberService.nextCreditNote(issueDate);

        CreditNote newCreditNote = CreditNote.issue(
                number.documentNumber(),
                number.financialYear(),
                salesReturn,
                issueDate,
                salesReturn.getReason(),
                user);

        CreditNote creditNote = creditNoteRepository.saveAndFlush(newCreditNote);

        List<CreditNoteLine> creditNoteLines = lines.stream()
                .map(line -> CreditNoteLine.create(creditNote, line))
                .toList();

        creditNoteLineRepository.saveAllAndFlush(creditNoteLines);

        creditNoteAccountingService.postCreditNote(creditNote);

        // Sort product IDs to keep inventory lock ordering deterministic.
        List<SalesReturnLine> restockLines = lines.stream()
                .filter(line -> "RESTOCK".equals(line.getDisposition()))
                .sorted(java.util.Comparator.comparing(
                        line -> line.getProduct().getId()))
                .toList();

        for (SalesReturnLine line : restockLines) {
            inventoryService.receiveSalesReturn(
                    line.getProduct().getId(),
                    line.getQuantity(),
                    line.getUnitCostSnapshot(),
                    salesReturnId,
                    "Restock from sales return " + salesReturn.getReturnNumber(),
                    username);
        }

        salesReturn.approve(user);

        // Cash payments, receipt allocations and prior credit applications
        // are separate components of the invoice settlement.
        BigDecimal cashPaid = invoicePaymentRepository
                .sumAmountByInvoiceId(invoiceId)
                .add(paymentAllocationRepository.sumAllocatedByInvoiceId(invoiceId));

        BigDecimal alreadyCredited = creditNoteApplicationRepository
                .sumAppliedByInvoiceId(invoiceId);

        BigDecimal outstanding = invoice.getGrandTotal()
                .subtract(cashPaid)
                .subtract(alreadyCredited)
                .max(ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal autoApply = creditNote.getGrandTotal()
                .min(outstanding)
                .setScale(2, RoundingMode.HALF_UP);

        if (autoApply.signum() > 0) {
            creditNoteApplicationRepository.saveAndFlush(
                    CreditNoteApplication.create(
                            creditNote, invoice, autoApply, user));
        }

        salesReturnRepository.flush();

        return toResponse(salesReturn, lines, previouslyReturned);
    }

    private BigDecimal proratedDelta(
            BigDecimal originalAmount,
            BigDecimal cumulativeQuantity,
            BigDecimal previouslyReturned,
            BigDecimal originalQuantity
    ) {
        return cumulativeAmount(
                originalAmount, cumulativeQuantity, originalQuantity)
                .subtract(cumulativeAmount(
                        originalAmount, previouslyReturned, originalQuantity))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal cumulativeAmount(
            BigDecimal originalAmount,
            BigDecimal cumulativeQuantity,
            BigDecimal originalQuantity
    ) {
        if (cumulativeQuantity.signum() == 0) {
            return ZERO;
        }

        if (cumulativeQuantity.compareTo(originalQuantity) == 0) {
            return money(originalAmount);
        }

        return money(originalAmount.multiply(cumulativeQuantity)
                .divide(originalQuantity, 2, RoundingMode.HALF_UP));
    }

    private SalesReturnResponse toResponse(
            SalesReturn salesReturn,
            List<SalesReturnLine> lines,
            Map<UUID, BigDecimal> previouslyReturned
    ) {
        List<SalesReturnResponse.ReturnLineResponse> lineResponses =
                lines.stream()
                        .map(line -> {
                            InvoiceLine original = line.getInvoiceLine();

                            return new SalesReturnResponse.ReturnLineResponse(
                                    line.getId(),
                                    original.getId(),
                                    original.getProduct().getId(),
                                    original.getSkuSnapshot(),
                                    original.getProductNameSnapshot(),
                                    original.getHsnCodeSnapshot(),
                                    original.getUomCodeSnapshot(),
                                    original.getQuantity(),
                                    previouslyReturned.get(original.getId()),
                                    line.getQuantity(),
                                    line.getDisposition(),
                                    line.getUnitSalePrice(),
                                    line.getDiscountAmount(),
                                    line.getTaxableValue(),
                                    line.getGstRateSnapshot(),
                                    line.getCgstAmount(),
                                    line.getSgstAmount(),
                                    line.getIgstAmount(),
                                    line.getLineTotal(),
                                    line.getUnitCostSnapshot()
                            );
                        })
                        .toList();

        return new SalesReturnResponse(
                salesReturn.getId(),
                salesReturn.getReturnNumber(),
                salesReturn.getInvoice().getId(),
                salesReturn.getInvoice().getInvoiceNumber(),
                salesReturn.getCustomer().getId(),
                salesReturn.getCustomer().getName(),
                salesReturn.getStatus(),
                salesReturn.getReason(),
                salesReturn.getReturnDate(),
                money(salesReturn.getSubtotal()),
                money(salesReturn.getDiscountTotal()),
                money(salesReturn.getTaxableTotal()),
                money(salesReturn.getCgstTotal()),
                money(salesReturn.getSgstTotal()),
                money(salesReturn.getIgstTotal()),
                money(salesReturn.getGrandTotal()),
                salesReturn.getCreatedAt(),
                lineResponses
        );
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal quantity(BigDecimal value) {
        return value.setScale(3, RoundingMode.UNNECESSARY);
    }
}
