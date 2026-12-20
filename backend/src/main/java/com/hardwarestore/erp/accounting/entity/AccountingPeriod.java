
package com.hardwarestore.erp.accounting.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "accounting_periods")
public class AccountingPeriod {

    public enum PeriodStatus {
        OPEN, CLOSED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "period_name", nullable = false, unique = true, length = 40)
    private String periodName;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private PeriodStatus status;

    @Column(name = "closed_at")
    private Instant closedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "closed_by")
    private AppUser closedBy;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected AccountingPeriod() {
    }

    public static AccountingPeriod create(
            String periodName,
            LocalDate startDate,
            LocalDate endDate
    ) {
        if (periodName == null || periodName.isBlank()) {
            throw new IllegalArgumentException("Period name is required.");
        }

        if (startDate == null || endDate == null || endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Invalid accounting period dates.");
        }

        AccountingPeriod period = new AccountingPeriod();
        period.periodName = periodName.trim();
        period.startDate = startDate;
        period.endDate = endDate;
        period.status = PeriodStatus.OPEN;

        return period;
    }

    public void close(AppUser user) {
        if (status == PeriodStatus.CLOSED) {
            throw new IllegalStateException("Accounting period is already closed.");
        }

        this.status = PeriodStatus.CLOSED;
        this.closedAt = Instant.now();
        this.closedBy = user;
    }

    public UUID getId() { return id; }
    public String getPeriodName() { return periodName; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public PeriodStatus getStatus() { return status; }
    public Instant getClosedAt() { return closedAt; }
    public AppUser getClosedBy() { return closedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
