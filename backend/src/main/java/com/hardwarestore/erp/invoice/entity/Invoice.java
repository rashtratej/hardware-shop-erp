package com.hardwarestore.erp.invoice.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.sales.entity.SalesOrder;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "invoices")
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "invoice_number", nullable = false, length = 40)
    private String invoiceNumber;

    @Column(name = "financial_year", nullable = false, length = 9)
    private String financialYear;

    @Column(name = "document_status", nullable = false, length = 12)
    private String documentStatus = "ISSUED";

    @Column(name = "invoice_date", nullable = false)
    private Instant invoiceDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_warehouse_id")
    private Warehouse defaultWarehouse;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sales_order_id")
    private SalesOrder salesOrder;

    @Column(name = "seller_name_snapshot", nullable = false, length = 160)
    private String sellerNameSnapshot;

    @Column(name = "seller_gstin_snapshot", length = 15)
    private String sellerGstinSnapshot;

    @Column(name = "seller_address_snapshot", nullable = false)
    private String sellerAddressSnapshot;

    @Column(name = "seller_state_code_snapshot", nullable = false, length = 2)
    private String sellerStateCodeSnapshot;

    @Column(name = "customer_name_snapshot", nullable = false, length = 160)
    private String customerNameSnapshot;

    @Column(name = "customer_gstin_snapshot", length = 15)
    private String customerGstinSnapshot;

    @Column(name = "customer_address_snapshot")
    private String customerAddressSnapshot;

    @Column(name = "place_of_supply_state_code", nullable = false, length = 2)
    private String placeOfSupplyStateCode;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "discount_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal discountTotal;

    @Column(name = "taxable_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableTotal;

    @Column(name = "cgst_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal cgstTotal;

    @Column(name = "sgst_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal sgstTotal;

    @Column(name = "igst_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal igstTotal;

    @Column(name = "grand_total", nullable = false, precision = 14, scale = 2)
    private BigDecimal grandTotal;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private AppUser createdBy;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "voided_at")
    private Instant voidedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voided_by")
    private AppUser voidedBy;

    @Column(name = "void_reason")
    private String voidReason;

    protected Invoice() {}

    public static Invoice issue(
            String invoiceNumber,
            String financialYear,
            Instant invoiceDate,
            LocalDate dueDate,
            Customer customer,
            Warehouse warehouse,
            SalesOrder salesOrder,
            String sellerName,
            String sellerGstin,
            String sellerAddress,
            String sellerStateCode,
            String customerName,
            String customerGstin,
            String customerAddress,
            String placeOfSupplyStateCode,
            BigDecimal subtotal,
            BigDecimal discountTotal,
            BigDecimal taxableTotal,
            BigDecimal cgstTotal,
            BigDecimal sgstTotal,
            BigDecimal igstTotal,
            BigDecimal grandTotal,
            AppUser createdBy
    ) {
        Invoice invoice = new Invoice();
        invoice.invoiceNumber = invoiceNumber;
        invoice.financialYear = financialYear;
        invoice.documentStatus = "ISSUED";
        invoice.invoiceDate = invoiceDate;
        invoice.dueDate = dueDate;
        invoice.customer = customer;
        invoice.defaultWarehouse = warehouse;
        invoice.salesOrder = salesOrder;
        invoice.sellerNameSnapshot = sellerName;
        invoice.sellerGstinSnapshot = sellerGstin;
        invoice.sellerAddressSnapshot = sellerAddress;
        invoice.sellerStateCodeSnapshot = sellerStateCode;
        invoice.customerNameSnapshot = customerName;
        invoice.customerGstinSnapshot = customerGstin;
        invoice.customerAddressSnapshot = customerAddress;
        invoice.placeOfSupplyStateCode = placeOfSupplyStateCode;
        invoice.subtotal = subtotal;
        invoice.discountTotal = discountTotal;
        invoice.taxableTotal = taxableTotal;
        invoice.cgstTotal = cgstTotal;
        invoice.sgstTotal = sgstTotal;
        invoice.igstTotal = igstTotal;
        invoice.grandTotal = grandTotal;
        invoice.createdBy = createdBy;
        invoice.issuedAt = Instant.now();
        return invoice;
    }

    public void voidInvoice(AppUser user, String reason) {
        if (!"ISSUED".equals(documentStatus)) {
            throw new IllegalStateException("Only issued invoices can be voided");
        }
        documentStatus = "VOID";
        voidedAt = Instant.now();
        voidedBy = user;
        voidReason = reason;
    }

    public UUID getId() { return id; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public String getFinancialYear() { return financialYear; }
    public String getDocumentStatus() { return documentStatus; }
    public Instant getInvoiceDate() { return invoiceDate; }
    public LocalDate getDueDate() { return dueDate; }
    public Customer getCustomer() { return customer; }
    public Warehouse getDefaultWarehouse() { return defaultWarehouse; }
    public SalesOrder getSalesOrder() { return salesOrder; }
    public String getSellerNameSnapshot() { return sellerNameSnapshot; }
    public String getSellerGstinSnapshot() { return sellerGstinSnapshot; }
    public String getSellerAddressSnapshot() { return sellerAddressSnapshot; }
    public String getSellerStateCodeSnapshot() { return sellerStateCodeSnapshot; }
    public String getCustomerNameSnapshot() { return customerNameSnapshot; }
    public String getCustomerGstinSnapshot() { return customerGstinSnapshot; }
    public String getCustomerAddressSnapshot() { return customerAddressSnapshot; }
    public String getPlaceOfSupplyStateCode() { return placeOfSupplyStateCode; }
    public BigDecimal getSubtotal() { return subtotal; }
    public BigDecimal getDiscountTotal() { return discountTotal; }
    public BigDecimal getTaxableTotal() { return taxableTotal; }
    public BigDecimal getCgstTotal() { return cgstTotal; }
    public BigDecimal getSgstTotal() { return sgstTotal; }
    public BigDecimal getIgstTotal() { return igstTotal; }
    public BigDecimal getGrandTotal() { return grandTotal; }
    public AppUser getCreatedBy() { return createdBy; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getVoidedAt() { return voidedAt; }
    public AppUser getVoidedBy() { return voidedBy; }
    public String getVoidReason() { return voidReason; }
}
