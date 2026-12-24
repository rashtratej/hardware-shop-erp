-- Atomic journal voucher numbering per Indian financial year.

CREATE TABLE journal_number_counters (
    financial_year CHAR(9) PRIMARY KEY,
    last_number BIGINT NOT NULL DEFAULT 0
        CHECK (last_number >= 0),

    CONSTRAINT chk_journal_counter_financial_year
        CHECK (
            financial_year ~ '^[0-9]{4}-[0-9]{4}$'
            AND substring(financial_year, 6, 4)::INTEGER =
                substring(financial_year, 1, 4)::INTEGER + 1
        )
);
