
package com.hardwarestore.erp.accounting.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "shop_settings")
public class ShopSettings {

    @Id
    @Column(name = "id", nullable = false)
    private Short id;

    @Column(name = "legal_name", nullable = false, length = 160)
    private String legalName;

    @Column(name = "trade_name", length = 160)
    private String tradeName;

    @Column(name = "address_line1", nullable = false, length = 200)
    private String addressLine1;

    @Column(name = "address_line2", length = 200)
    private String addressLine2;

    @Column(name = "city", nullable = false, length = 100)
    private String city;


    @Column(name = "postal_code", nullable = false, length = 10)
    private String postalCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "gstin", length = 15)
    private String gstin;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "state_code", nullable = false, length = 2)
    private String stateCode;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "currency_code", nullable = false, length = 3)
    private String currencyCode;

    @Column(name = "timezone", nullable = false, length = 64)
    private String timezone;

    @Column(name = "invoice_prefix", nullable = false, length = 20)
    private String invoicePrefix;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    @Column(name = "accounting_enabled", nullable = false)
    private boolean accountingEnabled;

    @Column(name = "accounting_activated_at")
    private Instant accountingActivatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "accounting_activated_by")
    private AppUser accountingActivatedBy;

    @Column(name = "accounting_go_live_date")
    private LocalDate accountingGoLiveDate;

    protected ShopSettings() {
    }

    public void activateAccounting(AppUser admin, LocalDate goLiveDate) {

        if (accountingEnabled) {
            throw new IllegalStateException(
                    "Accounting is already activated"
            );
        }

        if (admin == null || !"ADMIN".equals(admin.getRole()) || !admin.isActive()) {
            throw new IllegalArgumentException(
                    "An active administrator is required"
            );
        }

        if (goLiveDate == null) {
            throw new IllegalArgumentException(
                    "Accounting go-live date is required"
            );
        }

        this.accountingEnabled = true;
        this.accountingActivatedAt = Instant.now();
        this.accountingActivatedBy = admin;
        this.accountingGoLiveDate = goLiveDate;
    }

    public Short getId() {
        return id;
    }

    public String getLegalName() {
        return legalName;
    }

    public String getTradeName() {
        return tradeName;
    }

    public String getGstin() {
        return gstin;
    }

    public String getAddressLine1() {
        return addressLine1;
    }

    public String getAddressLine2() {
        return addressLine2;
    }

    public String getCity() {
        return city;
    }

    public String getStateCode() {
        return stateCode;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public String getTimezone() {
        return timezone;
    }

    public String getInvoicePrefix() {
        return invoicePrefix;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public boolean isAccountingEnabled() {
        return accountingEnabled;
    }

    public Instant getAccountingActivatedAt() {
        return accountingActivatedAt;
    }

    public AppUser getAccountingActivatedBy() {
        return accountingActivatedBy;
    }

    public LocalDate getAccountingGoLiveDate() {
        return accountingGoLiveDate;
    }
}
