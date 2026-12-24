
package com.hardwarestore.erp.invoice.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.dto.InvoiceLineResponse;
import com.hardwarestore.erp.invoice.dto.InvoiceListResponse;
import com.hardwarestore.erp.invoice.dto.InvoiceResponse;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.invoice.entity.InvoiceLine;
import com.hardwarestore.erp.invoice.repository.InvoiceLineRepository;
import com.hardwarestore.erp.invoice.repository.InvoiceRepository;
import com.hardwarestore.erp.payment.repository.InvoicePaymentRepository;
import com.hardwarestore.erp.payment.repository.PaymentAllocationRepository;
import com.hardwarestore.erp.sales.entity.SalesOrder;
import com.hardwarestore.erp.sales.entity.SalesOrderItem;
import com.hardwarestore.erp.sales.entity.SalesOrderStatus;
import com.hardwarestore.erp.sales.repository.SalesOrderItemRepository;
import com.hardwarestore.erp.sales.repository.SalesOrderRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteApplicationRepository;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class InvoiceService {

    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final InvoiceRepository invoiceRepository;
    private final InvoiceLineRepository invoiceLineRepository;
    private final SalesOrderRepository salesOrderRepository;
    private final SalesOrderItemRepository salesOrderItemRepository;
    private final AppUserRepository appUserRepository;
    private final WarehouseRepository warehouseRepository;
    private final InvoiceNumberService invoiceNumberService;
    private final InvoiceAccountingService invoiceAccountingService;
    private final InvoicePaymentRepository invoicePaymentRepository;
    private final PaymentAllocationRepository paymentAllocationRepository;
    private final CreditNoteApplicationRepository creditNoteApplicationRepository;

    @Value("${erp.seller.name:}")
    private String sellerName;

    @Value("${erp.seller.address:}")
    private String sellerAddress;

    @Value("${erp.seller.state-code:}")
    private String sellerStateCode;

    @Value("${erp.seller.gstin:}")
    private String sellerGstin;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            InvoiceLineRepository invoiceLineRepository,
            SalesOrderRepository salesOrderRepository,
            SalesOrderItemRepository salesOrderItemRepository,
            AppUserRepository appUserRepository,
            WarehouseRepository warehouseRepository,
            InvoiceNumberService invoiceNumberService,
            InvoiceAccountingService invoiceAccountingService,
            InvoicePaymentRepository invoicePaymentRepository,
            PaymentAllocationRepository paymentAllocationRepository,
            CreditNoteApplicationRepository creditNoteApplicationRepository
    ) {
        this.invoiceRepository = invoiceRepository;
        this.invoiceLineRepository = invoiceLineRepository;
        this.salesOrderRepository = salesOrderRepository;
        this.salesOrderItemRepository = salesOrderItemRepository;
        this.appUserRepository = appUserRepository;
        this.warehouseRepository = warehouseRepository;
        this.invoiceNumberService = invoiceNumberService;
        this.invoiceAccountingService = invoiceAccountingService;
        this.invoicePaymentRepository = invoicePaymentRepository;
        this.paymentAllocationRepository = paymentAllocationRepository;
        this.creditNoteApplicationRepository = creditNoteApplicationRepository;
    }

    @Transactional
    public InvoiceResponse issueFromSalesOrder(UUID salesOrderId, String username) {
        SalesOrder order = salesOrderRepository.findByIdForUpdate(salesOrderId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Sales order not found: " + salesOrderId));

        if (order.getStatus() != SalesOrderStatus.CONFIRMED) {
            throw new ResourceConflictException(
                    "Only confirmed sales orders can be invoiced");
        }

        if (invoiceRepository.findBySalesOrderId(salesOrderId).isPresent()) {
            throw new ResourceConflictException(
                    "An invoice already exists for this sales order");
        }

        validateSellerConfiguration();

        AppUser user = appUserRepository.findById(UUID.fromString(username))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"));

        Warehouse warehouse = warehouseRepository
                .findByCodeAndActiveTrue("MAIN")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active MAIN warehouse not found"));

        Customer customer = order.getCustomer();

        String customerStateCode = firstNonBlank(
                customer.getShippingStateCode(),
                customer.getBillingStateCode());

        validateStateCode(customerStateCode, "Customer place-of-supply state");

        String customerAddress = customerAddress(customer);

        List<SalesOrderItem> orderItems =
                salesOrderItemRepository
                        .findBySalesOrderIdOrderByLineNumber(order.getId());

        if (orderItems.isEmpty()) {
            throw new ResourceConflictException(
                    "Cannot invoice a sales order with no lines");
        }

        boolean intraState = sellerStateCode.equals(customerStateCode);

        BigDecimal subtotal = ZERO;
        BigDecimal taxableTotal = ZERO;
        BigDecimal cgstTotal = ZERO;
        BigDecimal sgstTotal = ZERO;
        BigDecimal igstTotal = ZERO;

        List<InvoiceLineData> lineData = new ArrayList<>();

        for (SalesOrderItem item : orderItems) {
            BigDecimal unitCost = item.getUnitCostSnapshot();

            if (unitCost == null || unitCost.signum() < 0) {
                throw new ResourceConflictException(
                        "Sales order line " + item.getLineNumber()
                                + " has no captured inventory cost");
            }

            BigDecimal taxable = money(item.getTaxableValue());
            BigDecimal gstRate = item.getGstRate();

            BigDecimal cgst = ZERO;
            BigDecimal sgst = ZERO;
            BigDecimal igst = ZERO;

            if (intraState) {
                BigDecimal halfRate = gstRate.divide(
                        new BigDecimal("2"), 4, RoundingMode.HALF_UP);

                cgst = tax(taxable, halfRate);
                sgst = tax(taxable, halfRate);
            } else {
                igst = tax(taxable, gstRate);
            }

            BigDecimal lineTotal = taxable
                    .add(cgst)
                    .add(sgst)
                    .add(igst)
                    .setScale(2, RoundingMode.HALF_UP);

            lineData.add(new InvoiceLineData(
                    item,
                    taxable,
                    cgst,
                    sgst,
                    igst,
                    lineTotal,
                    money(unitCost)
            ));

            subtotal = subtotal.add(money(
                    item.getQuantity().multiply(item.getUnitSalePrice())));
            taxableTotal = taxableTotal.add(taxable);
            cgstTotal = cgstTotal.add(cgst);
            sgstTotal = sgstTotal.add(sgst);
            igstTotal = igstTotal.add(igst);
        }

        subtotal = money(subtotal);
        taxableTotal = money(taxableTotal);
        cgstTotal = money(cgstTotal);
        sgstTotal = money(sgstTotal);
        igstTotal = money(igstTotal);

        BigDecimal grandTotal = money(
                taxableTotal
                        .add(cgstTotal)
                        .add(sgstTotal)
                        .add(igstTotal));

        Instant now = Instant.now();
        LocalDate invoiceLocalDate = now.atZone(INDIA_ZONE).toLocalDate();
        LocalDate dueDate = invoiceLocalDate.plusDays(
                customer.getPaymentTermsDays()
        );

        InvoiceNumberService.NumberedInvoice numbered =
                invoiceNumberService.next(invoiceLocalDate);

        Invoice invoice = Invoice.issue(
                numbered.invoiceNumber(),
                numbered.financialYear(),
                now,
                dueDate,
                customer,
                warehouse,
                order,
                sellerName.trim(),
                blankToNull(sellerGstin),
                sellerAddress.trim(),
                sellerStateCode,
                customer.getName(),
                blankToNull(customer.getGstin()),
                customerAddress,
                customerStateCode,
                subtotal,
                ZERO,
                taxableTotal,
                cgstTotal,
                sgstTotal,
                igstTotal,
                grandTotal,
                user
        );

        invoice = invoiceRepository.saveAndFlush(invoice);

        List<InvoiceLine> invoiceLines = new ArrayList<>();

        for (InvoiceLineData data : lineData) {
            SalesOrderItem item = data.item();

            invoiceLines.add(InvoiceLine.create(
                    invoice,
                    item.getLineNumber(),
                    warehouse,
                    item.getProduct(),
                    item.getSkuSnapshot(),
                    item.getProductNameSnapshot(),
                    item.getHsnCodeSnapshot(),
                    item.getUomCodeSnapshot(),
                    item.getQuantity(),
                    money(item.getUnitSalePrice()),
                    ZERO,
                    data.taxable(),
                    item.getGstRate(),
                    data.cgst(),
                    data.sgst(),
                    data.igst(),
                    data.lineTotal(),
                    data.unitCost()
            ));
        }

        invoiceLineRepository.saveAll(invoiceLines);
        invoiceAccountingService.postInvoice(invoice);
        order.markInvoiced();
        salesOrderRepository.save(order);

        return toResponse(invoice, invoiceLines);
    }

    @Transactional
    public InvoiceResponse voidInvoice(
            UUID invoiceId,
            String username,
            String reason
    ) {
        Invoice invoice = invoiceRepository.findByIdForUpdate(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found: " + invoiceId));

        if (username == null || username.isBlank()) {
            throw new ResourceConflictException("Invalid authenticated user.");
        }

        UUID userId;
        try {
            userId = UUID.fromString(username);
        } catch (IllegalArgumentException exception) {
            throw new ResourceConflictException("Invalid authenticated user.");
        }

        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found: " + userId));

        if (!user.isActive()) {
            throw new ResourceConflictException(
                    "An active user is required to void an invoice.");
        }

        if (!"ISSUED".equals(invoice.getDocumentStatus())) {
            throw new ResourceConflictException(
                    "Only issued invoices can be voided.");
        }

        if (reason == null || reason.isBlank()) {
            throw new ResourceConflictException(
                    "A reason is required to void an invoice.");
        }

        String normalizedReason = reason.trim();
        if (normalizedReason.length() > 500) {
            throw new ResourceConflictException(
                    "Void reason cannot exceed 500 characters.");
        }

        ensureInvoiceHasNoSettlementActivity(invoice.getId());

        // Reverse and post any existing invoice journal before changing
        // the invoice status. Both operations join this transaction.
        invoiceAccountingService.reverseInvoice(invoice, userId);
        invoice.voidInvoice(user, normalizedReason);

        List<InvoiceLine> lines =
                invoiceLineRepository.findByInvoiceIdOrderByLineNumber(
                        invoice.getId());

        return toResponse(invoice, lines);
    }

    private void ensureInvoiceHasNoSettlementActivity(UUID invoiceId) {
        BigDecimal directPayments =
                invoicePaymentRepository.sumAmountByInvoiceId(invoiceId);

        BigDecimal receiptAllocations =
                paymentAllocationRepository.sumAllocatedByInvoiceId(invoiceId);

        BigDecimal creditNotesApplied =
                creditNoteApplicationRepository.sumAppliedByInvoiceId(invoiceId);

        if (directPayments.signum() > 0) {
            throw new ResourceConflictException(
                    "Cannot void an invoice with recorded direct payments. "
                            + "Reverse or resolve the payments first.");
        }

        if (receiptAllocations.signum() > 0) {
            throw new ResourceConflictException(
                    "Cannot void an invoice with allocated customer receipts. "
                            + "Reverse or resolve the receipt allocations first.");
        }

        if (creditNotesApplied.signum() > 0) {
            throw new ResourceConflictException(
                    "Cannot void an invoice with applied credit notes. "
                            + "Resolve the credit-note applications first.");
        }
    }

    @Transactional(readOnly = true)
    public Page<InvoiceListResponse> getInvoices(Pageable pageable) {
        return invoiceRepository.findAll(pageable)
                .map(invoice -> new InvoiceListResponse(
                        invoice.getId(),
                        invoice.getInvoiceNumber(),
                        invoice.getFinancialYear(),
                        invoice.getDocumentStatus(),
                        invoice.getInvoiceDate(),
                        invoice.getDueDate(),
                        invoice.getSalesOrder() == null
                                ? null
                                : invoice.getSalesOrder().getId(),
                        invoice.getCustomer().getId(),
                        invoice.getCustomerNameSnapshot(),
                        invoice.getGrandTotal()
                ));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(UUID invoiceId) {
        Invoice invoice = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Invoice not found: " + invoiceId));

        List<InvoiceLine> lines =
                invoiceLineRepository.findByInvoiceIdOrderByLineNumber(
                        invoice.getId());

        return toResponse(invoice, lines);
    }

    private InvoiceResponse toResponse(
            Invoice invoice,
            List<InvoiceLine> lines
    ) {
        List<InvoiceLineResponse> lineResponses = lines.stream()
                .map(line -> new InvoiceLineResponse(
                        line.getId(),
                        line.getLineNumber(),
                        line.getSkuSnapshot(),
                        line.getProductNameSnapshot(),
                        line.getHsnCodeSnapshot(),
                        line.getUomCodeSnapshot(),
                        line.getQuantity(),
                        line.getUnitSalePrice(),
                        line.getDiscountAmount(),
                        line.getTaxableValue(),
                        line.getGstRateSnapshot(),
                        line.getCgstAmount(),
                        line.getSgstAmount(),
                        line.getIgstAmount(),
                        line.getLineTotal()
                ))
                .toList();

        return new InvoiceResponse(
                invoice.getId(),
                invoice.getInvoiceNumber(),
                invoice.getFinancialYear(),
                invoice.getDocumentStatus(),
                invoice.getInvoiceDate(),
                invoice.getDueDate(),
                invoice.getSalesOrder() == null
                        ? null
                        : invoice.getSalesOrder().getId(),
                invoice.getSellerNameSnapshot(),
                invoice.getSellerGstinSnapshot(),
                invoice.getSellerAddressSnapshot(),
                invoice.getSellerStateCodeSnapshot(),
                invoice.getCustomerNameSnapshot(),
                invoice.getCustomerGstinSnapshot(),
                invoice.getCustomerAddressSnapshot(),
                invoice.getPlaceOfSupplyStateCode(),
                invoice.getSubtotal(),
                invoice.getDiscountTotal(),
                invoice.getTaxableTotal(),
                invoice.getCgstTotal(),
                invoice.getSgstTotal(),
                invoice.getIgstTotal(),
                invoice.getGrandTotal(),
                invoice.getVoidedAt(),
                invoice.getVoidedBy() == null
                        ? null
                        : invoice.getVoidedBy().getId(),
                invoice.getVoidedBy() == null
                        ? null
                        : invoice.getVoidedBy().getDisplayName(),
                invoice.getVoidReason(),
                lineResponses
        );
    }

    private void validateSellerConfiguration() {
        if (sellerName == null || sellerName.isBlank()) {
            throw new ResourceConflictException(
                    "Configure erp.seller.name before issuing invoices");
        }

        if (sellerAddress == null || sellerAddress.isBlank()) {
            throw new ResourceConflictException(
                    "Configure erp.seller.address before issuing invoices");
        }

        validateStateCode(sellerStateCode, "Seller state code");

        if (sellerGstin != null && !sellerGstin.isBlank()
                && !sellerGstin.trim().matches(
                "^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")) {
            throw new ResourceConflictException(
                    "Configured seller GSTIN is invalid");
        }
    }

    private void validateStateCode(String code, String label) {
        if (code == null || !code.trim().matches("^[0-9]{2}$")) {
            throw new ResourceConflictException(
                    label + " must be a valid two-digit state code");
        }
    }

    private String customerAddress(Customer customer) {
        boolean shippingAvailable =
                customer.getShippingAddressLine1() != null
                        || customer.getShippingCity() != null
                        || customer.getShippingState() != null;

        String line1 = shippingAvailable
                ? customer.getShippingAddressLine1()
                : customer.getBillingAddressLine1();

        String line2 = shippingAvailable
                ? customer.getShippingAddressLine2()
                : customer.getBillingAddressLine2();

        String city = shippingAvailable
                ? customer.getShippingCity()
                : customer.getBillingCity();

        String state = shippingAvailable
                ? customer.getShippingState()
                : customer.getBillingState();

        String postalCode = shippingAvailable
                ? customer.getShippingPostalCode()
                : customer.getBillingPostalCode();

        return Stream.of(line1, line2, city, state, postalCode)
                .filter(value -> value != null && !value.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(", "));
    }

    private String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first.trim();
        }
        return second == null ? null : second.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim();
    }

    private BigDecimal tax(BigDecimal taxable, BigDecimal rate) {
        return taxable.multiply(rate)
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private record InvoiceLineData(
            SalesOrderItem item,
            BigDecimal taxable,
            BigDecimal cgst,
            BigDecimal sgst,
            BigDecimal igst,
            BigDecimal lineTotal,
            BigDecimal unitCost
    ) {}
}
