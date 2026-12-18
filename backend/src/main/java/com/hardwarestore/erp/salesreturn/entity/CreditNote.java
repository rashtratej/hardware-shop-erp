package com.hardwarestore.erp.salesreturn.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "credit_notes")
public class CreditNote {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "credit_note_number", nullable = false, length = 40)
    private String creditNoteNumber;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "financial_year", nullable = false, columnDefinition = "char(9)")
    private String financialYear;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sales_return_id", nullable = false, unique = true)
    private SalesReturn salesReturn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Column(nullable = false, length = 12)
    private String status = "ISSUED";

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "seller_name_snapshot", nullable = false, length = 160)
    private String sellerNameSnapshot;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "seller_gstin_snapshot", columnDefinition = "char(15)")
    private String sellerGstinSnapshot;

    @Column(name = "seller_address_snapshot", nullable = false)
    private String sellerAddressSnapshot;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "seller_state_code_snapshot", nullable = false, columnDefinition = "char(2)")
    private String sellerStateCodeSnapshot;

    @Column(name = "customer_name_snapshot", nullable = false, length = 160)
    private String customerNameSnapshot;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "customer_gstin_snapshot", columnDefinition = "char(15)")
    private String customerGstinSnapshot;

    @Column(name = "customer_address_snapshot")
    private String customerAddressSnapshot;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "place_of_supply_state_code", nullable = false, columnDefinition = "char(2)")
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

    @Column(nullable = false, length = 500)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "issued_by", nullable = false, updatable = false)
    private AppUser issuedBy;

    @Generated(event = EventType.INSERT)
    @Column(name = "issued_at", nullable = false, insertable = false, updatable = false)
    private Instant issuedAt;

    protected CreditNote() {
    }

    public static CreditNote issue(
            String creditNoteNumber,
            String financialYear,
            SalesReturn salesReturn,
            LocalDate issueDate,
            String reason,
            AppUser issuedBy
    ) {
        Invoice invoice = salesReturn.getInvoice();

        CreditNote note = new CreditNote();
        note.creditNoteNumber = creditNoteNumber;
        note.financialYear = financialYear;
        note.salesReturn = salesReturn;
        note.invoice = invoice;
        note.customer = salesReturn.getCustomer();
        note.issueDate = issueDate;

        note.sellerNameSnapshot = invoice.getSellerNameSnapshot();
        note.sellerGstinSnapshot = invoice.getSellerGstinSnapshot();
        note.sellerAddressSnapshot = invoice.getSellerAddressSnapshot();
        note.sellerStateCodeSnapshot = invoice.getSellerStateCodeSnapshot();

        note.customerNameSnapshot = invoice.getCustomerNameSnapshot();
        note.customerGstinSnapshot = invoice.getCustomerGstinSnapshot();
        note.customerAddressSnapshot = invoice.getCustomerAddressSnapshot();
        note.placeOfSupplyStateCode = invoice.getPlaceOfSupplyStateCode();

        note.subtotal = salesReturn.getSubtotal();
        note.discountTotal = salesReturn.getDiscountTotal();
        note.taxableTotal = salesReturn.getTaxableTotal();
        note.cgstTotal = salesReturn.getCgstTotal();
        note.sgstTotal = salesReturn.getSgstTotal();
        note.igstTotal = salesReturn.getIgstTotal();
        note.grandTotal = salesReturn.getGrandTotal();
        note.reason = reason;
        note.issuedBy = issuedBy;
        return note;
    }

    public UUID getId() { return id; }
    public String getCreditNoteNumber() { return creditNoteNumber; }
    public String getFinancialYear() { return financialYear; }
    public SalesReturn getSalesReturn() { return salesReturn; }
    public Invoice getInvoice() { return invoice; }
    public Customer getCustomer() { return customer; }
    public String getStatus() { return status; }
    public LocalDate getIssueDate() { return issueDate; }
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
    public String getReason() { return reason; }
    public AppUser getIssuedBy() { return issuedBy; }
    public Instant getIssuedAt() { return issuedAt; }
}
