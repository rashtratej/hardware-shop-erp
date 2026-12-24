
package com.hardwarestore.erp.accounting.entity;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "journal_lines")
public class JournalLine {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "journal_entry_id", nullable = false)
    private JournalEntry journalEntry;

    @Column(name = "line_number", nullable = false)
    private Integer lineNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private ChartOfAccount account;

    @Column(length = 300)
    private String description;

    @Column(name = "debit_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal debitAmount;

    @Column(name = "credit_amount", nullable = false, precision = 18, scale = 2)
    private BigDecimal creditAmount;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected JournalLine() {
    }

    public static JournalLine debit(
            int lineNumber,
            ChartOfAccount account,
            BigDecimal amount,
            String description
    ) {
        return create(
                lineNumber, account, amount, BigDecimal.ZERO, description, true
        );
    }

    public static JournalLine credit(
            int lineNumber,
            ChartOfAccount account,
            BigDecimal amount,
            String description
    ) {
        return create(
                lineNumber, account, BigDecimal.ZERO, amount, description, true
        );
    }

    public static JournalLine reversalDebit(
            int lineNumber,
            ChartOfAccount account,
            BigDecimal amount,
            String description
    ) {
        return create(
                lineNumber, account, amount, BigDecimal.ZERO, description, false
        );
    }

    public static JournalLine reversalCredit(
            int lineNumber,
            ChartOfAccount account,
            BigDecimal amount,
            String description
    ) {
        return create(
                lineNumber, account, BigDecimal.ZERO, amount, description, false
        );
    }

    private static JournalLine create(
            int lineNumber,
            ChartOfAccount account,
            BigDecimal debit,
            BigDecimal credit,
            String description,
            boolean requireActiveAccount
    ) {
        if (lineNumber <= 0 || account == null
                || (requireActiveAccount && !account.isActive())) {
            throw new IllegalArgumentException(
                    "Positive line number and a valid account are required."
            );
        }

        if (debit == null || credit == null
                || debit.signum() < 0 || credit.signum() < 0
                || (debit.signum() > 0 && credit.signum() > 0)
                || (debit.signum() == 0 && credit.signum() == 0)) {
            throw new IllegalArgumentException(
                    "Exactly one positive debit or credit amount is required."
            );
        }

        JournalLine line = new JournalLine();
        line.lineNumber = lineNumber;
        line.account = account;
        line.debitAmount = debit.setScale(2, java.math.RoundingMode.UNNECESSARY);
        line.creditAmount = credit.setScale(2, java.math.RoundingMode.UNNECESSARY);
        line.description = description;

        return line;
    }

    void attachTo(JournalEntry entry) {
        if (journalEntry != null) {
            throw new IllegalStateException("Journal line is already attached.");
        }
        this.journalEntry = entry;
    }

    void detachFromEntry() {
        this.journalEntry = null;
    }

    public UUID getId() { return id; }
    public JournalEntry getJournalEntry() { return journalEntry; }
    public Integer getLineNumber() { return lineNumber; }
    public ChartOfAccount getAccount() { return account; }
    public String getDescription() { return description; }
    public BigDecimal getDebitAmount() { return debitAmount; }
    public BigDecimal getCreditAmount() { return creditAmount; }
    public Instant getCreatedAt() { return createdAt; }
}
