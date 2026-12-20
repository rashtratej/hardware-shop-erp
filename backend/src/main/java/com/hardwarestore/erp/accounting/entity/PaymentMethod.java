
package com.hardwarestore.erp.accounting.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_methods")
public class PaymentMethod {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "method_code", nullable = false, unique = true, length = 30)
    private String methodCode;

    @Column(name = "method_name", nullable = false, length = 80)
    private String methodName;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "settlement_account_id", nullable = false)
    private ChartOfAccount settlementAccount;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "supports_gateway", nullable = false)
    private boolean supportsGateway;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private Instant updatedAt;

    protected PaymentMethod() {
    }

    public void updateConfiguration(
            String methodName,
            ChartOfAccount settlementAccount,
            boolean supportsGateway
    ) {
        if (methodName == null || methodName.isBlank()) {
            throw new IllegalArgumentException("Payment method name is required.");
        }

        if (settlementAccount == null || !settlementAccount.isActive()) {
            throw new IllegalArgumentException(
                    "An active settlement account is required."
            );
        }

        this.methodName = methodName.trim();
        this.settlementAccount = settlementAccount;
        this.supportsGateway = supportsGateway;
    }

    public void changeActiveStatus(boolean active) {
        this.active = active;
    }

    public UUID getId() { return id; }
    public String getMethodCode() { return methodCode; }
    public String getMethodName() { return methodName; }
    public ChartOfAccount getSettlementAccount() { return settlementAccount; }
    public boolean isActive() { return active; }
    public boolean isSupportsGateway() { return supportsGateway; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
