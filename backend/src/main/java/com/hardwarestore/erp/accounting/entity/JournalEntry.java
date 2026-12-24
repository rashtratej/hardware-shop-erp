
package com.hardwarestore.erp.accounting.entity;

import com.hardwarestore.erp.auth.entity.AppUser;
import jakarta.persistence.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "journal_entries")
public class JournalEntry {

    public enum JournalStatus {
        DRAFT, POSTED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "journal_number", nullable = false, unique = true, length = 40)
    private String journalNumber;

    @Column(name = "journal_date", nullable = false)
    private LocalDate journalDate;

    @Column(nullable = false, length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private JournalStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "accounting_period_id", nullable = false)
    private AccountingPeriod accountingPeriod;

    @Column(name = "source_type", length = 60)
    private String sourceType;

    @Column(name = "source_id")
    private UUID sourceId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reversal_of_id")
    private JournalEntry reversalOf;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private AppUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "posted_by")
    private AppUser postedBy;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "posted_at")
    private Instant postedAt;

    @OneToMany(mappedBy = "journalEntry", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNumber ASC")
    private List<JournalLine> lines = new ArrayList<>();

    protected JournalEntry() {
    }

    public static JournalEntry create(
            String journalNumber,
            LocalDate journalDate,
            String description,
            AccountingPeriod accountingPeriod,
            String sourceType,
            UUID sourceId,
            AppUser createdBy
    ) {
        if (journalNumber == null || journalNumber.isBlank()) {
            throw new IllegalArgumentException("Journal number is required.");
        }

        if (journalDate == null || accountingPeriod == null || createdBy == null) {
            throw new IllegalArgumentException("Journal date, period and creator are required.");
        }

        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Journal description is required.");
        }

        if ((sourceType == null) != (sourceId == null)) {
            throw new IllegalArgumentException(
                    "Source type and source ID must both be provided or both be null."
            );
        }

        if (accountingPeriod.getStatus() != AccountingPeriod.PeriodStatus.OPEN
                || journalDate.isBefore(accountingPeriod.getStartDate())
                || journalDate.isAfter(accountingPeriod.getEndDate())) {
            throw new IllegalArgumentException(
                    "Journal date must belong to an open accounting period."
            );
        }

        JournalEntry entry = new JournalEntry();
        entry.journalNumber = journalNumber.trim();
        entry.journalDate = journalDate;
        entry.description = description.trim();
        entry.accountingPeriod = accountingPeriod;
        entry.sourceType = sourceType;
        entry.sourceId = sourceId;
        entry.createdBy = createdBy;
        entry.status = JournalStatus.DRAFT;

        return entry;
    }

    public static JournalEntry createReversal(
            String journalNumber,
            LocalDate reversalDate,
            String description,
            AccountingPeriod accountingPeriod,
            JournalEntry original,
            AppUser createdBy
    ) {
        if (original == null
                || original.getStatus() != JournalStatus.POSTED) {
            throw new IllegalArgumentException(
                    "Only a posted journal entry can be reversed."
            );
        }

        JournalEntry reversal = create(
                journalNumber,
                reversalDate,
                description,
                accountingPeriod,
                null,
                null,
                createdBy
        );

        // Set this before the initial INSERT. The database trigger
        // prohibits changing reversal_of_id during DRAFT -> POSTED.
        reversal.reversalOf = original;

        return reversal;
    }

    public void addLine(JournalLine line) {
        requireDraft();

        if (line == null) {
            throw new IllegalArgumentException("Journal line is required.");
        }

        line.attachTo(this);
        lines.add(line);
    }

    public void removeLine(JournalLine line) {
        requireDraft();

        if (lines.remove(line)) {
            line.detachFromEntry();
        }
    }

    public void markPosted(AppUser user) {
        requireDraft();

        if (user == null) {
            throw new IllegalArgumentException("Posting user is required.");
        }

        this.status = JournalStatus.POSTED;
        this.postedBy = user;
        this.postedAt = Instant.now();
    }

    public boolean isReversal() {
        return reversalOf != null;
    }

    private void requireDraft() {
        if (status != JournalStatus.DRAFT) {
            throw new IllegalStateException(
                    "Posted journal entries are immutable."
            );
        }
    }

    public UUID getId() { return id; }
    public String getJournalNumber() { return journalNumber; }
    public LocalDate getJournalDate() { return journalDate; }
    public String getDescription() { return description; }
    public JournalStatus getStatus() { return status; }
    public AccountingPeriod getAccountingPeriod() { return accountingPeriod; }
    public String getSourceType() { return sourceType; }
    public UUID getSourceId() { return sourceId; }
    public JournalEntry getReversalOf() { return reversalOf; }
    public AppUser getCreatedBy() { return createdBy; }
    public AppUser getPostedBy() { return postedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPostedAt() { return postedAt; }
    public List<JournalLine> getLines() {
        return Collections.unmodifiableList(lines);
    }
}
