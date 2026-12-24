package com.hardwarestore.erp.payables.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.supplier.entity.Supplier;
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
@Table(name = "supplier_credits")
public class SupplierCredit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "credit_number", nullable = false, length = 40)
    private String creditNumber;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "financial_year", nullable = false, columnDefinition = "char(9)")
    private String financialYear;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_return_id", nullable = false, unique = true)
    private SupplierReturn supplierReturn;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Column(name = "supplier_credit_note_number", length = 100)
    private String supplierCreditNoteNumber;

    @Column(nullable = false, length = 12)
    private String status = "ISSUED";

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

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
    @JoinColumn(name = "issued_by", nullable = false, updatable = false)
    private AppUser issuedBy;

    @Generated(event = EventType.INSERT)
    @Column(name = "issued_at", nullable = false, insertable = false, updatable = false)
    private Instant issuedAt;

    protected SupplierCredit() {
    }

    public static SupplierCredit issue(
            String creditNumber,
            String financialYear,
            SupplierReturn supplierReturn,
            LocalDate issueDate,
            String supplierCreditNoteNumber,
            AppUser issuedBy
    ) {
        SupplierCredit credit = new SupplierCredit();
        credit.creditNumber = creditNumber;
        credit.financialYear = financialYear;
        credit.supplierReturn = supplierReturn;
        credit.supplier = supplierReturn.getSupplier();
        credit.supplierCreditNoteNumber = normalize(supplierCreditNoteNumber);
        credit.issueDate = issueDate;
        credit.taxableTotal = supplierReturn.getTaxableCreditTotal();
        credit.cgstTotal = supplierReturn.getCgstCreditTotal();
        credit.sgstTotal = supplierReturn.getSgstCreditTotal();
        credit.igstTotal = supplierReturn.getIgstCreditTotal();
        credit.grandTotal = supplierReturn.getCreditTotal();
        credit.issuedBy = issuedBy;
        return credit;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public UUID getId() { return id; }
    public String getCreditNumber() { return creditNumber; }
    public String getFinancialYear() { return financialYear; }
    public SupplierReturn getSupplierReturn() { return supplierReturn; }
    public Supplier getSupplier() { return supplier; }
    public String getSupplierCreditNoteNumber() { return supplierCreditNoteNumber; }
    public String getStatus() { return status; }
    public LocalDate getIssueDate() { return issueDate; }
    public BigDecimal getTaxableTotal() { return taxableTotal; }
    public BigDecimal getCgstTotal() { return cgstTotal; }
    public BigDecimal getSgstTotal() { return sgstTotal; }
    public BigDecimal getIgstTotal() { return igstTotal; }
    public BigDecimal getGrandTotal() { return grandTotal; }
    public AppUser getIssuedBy() { return issuedBy; }
    public Instant getIssuedAt() { return issuedAt; }
}
