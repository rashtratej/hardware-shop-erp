
package com.hardwarestore.erp.accounting.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chart_of_accounts")
public class ChartOfAccount {

    public enum AccountType {
        ASSET, LIABILITY, EQUITY, INCOME, EXPENSE
    }

    public enum NormalBalance {
        DEBIT, CREDIT
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "account_code", nullable = false, unique = true, length = 30)
    private String accountCode;

    @Column(name = "account_name", nullable = false, length = 120)
    private String accountName;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 20)
    private AccountType accountType;

    @Enumerated(EnumType.STRING)
    @Column(name = "normal_balance", nullable = false, length = 6)
    private NormalBalance normalBalance;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_account_id")
    private ChartOfAccount parentAccount;

    @Column(name = "system_account", nullable = false)
    private boolean systemAccount;

    @Column(nullable = false)
    private boolean active;

    @Column(length = 500)
    private String description;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected ChartOfAccount() {
    }

    public void updateDetails(
            String accountName,
            ChartOfAccount parentAccount,
            String description
    ) {
        if (systemAccount) {
            throw new IllegalStateException(
                    "System account details cannot be modified through this operation."
            );
        }

        this.accountName = accountName.trim();
        this.parentAccount = parentAccount;
        this.description = description;
    }

    public void changeActiveStatus(boolean active) {
        if (systemAccount && !active) {
            throw new IllegalStateException(
                    "System accounts cannot be deactivated."
            );
        }
        this.active = active;
    }

    public UUID getId() { return id; }
    public String getAccountCode() { return accountCode; }
    public String getAccountName() { return accountName; }
    public AccountType getAccountType() { return accountType; }
    public NormalBalance getNormalBalance() { return normalBalance; }
    public ChartOfAccount getParentAccount() { return parentAccount; }
    public boolean isSystemAccount() { return systemAccount; }
    public boolean isActive() { return active; }
    public String getDescription() { return description; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
