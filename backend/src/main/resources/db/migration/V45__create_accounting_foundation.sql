-- V45: Accounting foundation.
-- No historical transactions are posted by this migration.

-- ---------------------------------------------------------
-- 1. Accounting activation and configuration
-- ---------------------------------------------------------

ALTER TABLE shop_settings
    ADD COLUMN accounting_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN accounting_activated_at TIMESTAMPTZ,
    ADD COLUMN accounting_activated_by UUID
        REFERENCES app_users(id) ON DELETE RESTRICT,
    ADD COLUMN accounting_go_live_date DATE;

ALTER TABLE shop_settings
    ADD CONSTRAINT chk_shop_settings_accounting_activation
    CHECK (
        (
            accounting_enabled = FALSE
            AND accounting_activated_at IS NULL
            AND accounting_activated_by IS NULL
            AND accounting_go_live_date IS NULL
        )
        OR
        (
            accounting_enabled = TRUE
            AND accounting_activated_at IS NOT NULL
            AND accounting_activated_by IS NOT NULL
            AND accounting_go_live_date IS NOT NULL
        )
    );

-- ---------------------------------------------------------
-- 2. Chart of accounts
-- ---------------------------------------------------------

CREATE TABLE chart_of_accounts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    account_code VARCHAR(30) NOT NULL UNIQUE,
    account_name VARCHAR(120) NOT NULL,

    account_type VARCHAR(20) NOT NULL
        CHECK (
            account_type IN (
                'ASSET',
                'LIABILITY',
                'EQUITY',
                'INCOME',
                'EXPENSE'
            )
        ),

    normal_balance VARCHAR(6) NOT NULL
        CHECK (normal_balance IN ('DEBIT', 'CREDIT')),

    parent_account_id UUID
        REFERENCES chart_of_accounts(id) ON DELETE RESTRICT,

    system_account BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,

    description VARCHAR(500),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_chart_account_not_own_parent
        CHECK (parent_account_id IS NULL OR parent_account_id <> id)
);

CREATE INDEX idx_chart_of_accounts_parent
    ON chart_of_accounts(parent_account_id);

CREATE INDEX idx_chart_of_accounts_type_active
    ON chart_of_accounts(account_type, active);

-- Initial system chart of accounts.
-- Account codes are stable identifiers used by posting services.

INSERT INTO chart_of_accounts (
    account_code, account_name, account_type, normal_balance,
    system_account, description
)
VALUES
    ('1000', 'Cash on Hand', 'ASSET', 'DEBIT', TRUE, 'Physical cash'),
    ('1010', 'Bank Current Account', 'ASSET', 'DEBIT', TRUE, 'Bank settlement account'),
    ('1020', 'UPI Clearing', 'ASSET', 'DEBIT', TRUE, 'UPI settlement clearing'),
    ('1030', 'Card Clearing', 'ASSET', 'DEBIT', TRUE, 'Card settlement clearing'),
    ('1040', 'Cheque Clearing', 'ASSET', 'DEBIT', TRUE, 'Cheque settlement clearing'),
    ('1050', 'Other Payment Clearing', 'ASSET', 'DEBIT', TRUE, 'Other payment settlement clearing'),

    ('1100', 'Accounts Receivable', 'ASSET', 'DEBIT', TRUE, 'Customer outstanding balances'),
    ('1200', 'Inventory', 'ASSET', 'DEBIT', TRUE, 'Inventory carrying value'),

    ('1300', 'Input CGST', 'ASSET', 'DEBIT', TRUE, 'Eligible input CGST credit'),
    ('1310', 'Input SGST', 'ASSET', 'DEBIT', TRUE, 'Eligible input SGST credit'),
    ('1320', 'Input IGST', 'ASSET', 'DEBIT', TRUE, 'Eligible input IGST credit'),

    ('2000', 'Accounts Payable', 'LIABILITY', 'CREDIT', TRUE, 'Supplier outstanding balances'),
    ('2100', 'Goods Received Not Invoiced', 'LIABILITY', 'CREDIT', TRUE, 'GRNI clearing'),
    ('2200', 'Output CGST', 'LIABILITY', 'CREDIT', TRUE, 'Output CGST liability'),
    ('2210', 'Output SGST', 'LIABILITY', 'CREDIT', TRUE, 'Output SGST liability'),
    ('2220', 'Output IGST', 'LIABILITY', 'CREDIT', TRUE, 'Output IGST liability'),
    ('2300', 'Customer Advances', 'LIABILITY', 'CREDIT', TRUE, 'Unallocated customer receipts'),
    ('2400', 'Customer Credit Liability', 'LIABILITY', 'CREDIT', TRUE, 'Unsettled customer credit notes'),

    ('3000', 'Owner Capital', 'EQUITY', 'CREDIT', TRUE, 'Owner capital'),
    ('3100', 'Retained Earnings', 'EQUITY', 'CREDIT', TRUE, 'Accumulated retained earnings'),

    ('4000', 'Sales Revenue', 'INCOME', 'CREDIT', TRUE, 'Sales revenue'),
    ('4010', 'Sales Returns', 'INCOME', 'DEBIT', TRUE, 'Sales returns and revenue contra'),

    ('5000', 'Cost of Goods Sold', 'EXPENSE', 'DEBIT', TRUE, 'Inventory cost of goods sold'),
    ('5010', 'Purchase Price Variance', 'EXPENSE', 'DEBIT', TRUE, 'Supplier bill versus GRNI variance'),
    ('5020', 'Operating Expenses', 'EXPENSE', 'DEBIT', TRUE, 'General operating expenses'),
    ('5030', 'Ineligible GST Expense', 'EXPENSE', 'DEBIT', TRUE, 'Non-recoverable GST on expenses'),
    ('5040', 'Damaged Stock Write-off', 'EXPENSE', 'DEBIT', TRUE, 'Non-resellable damaged inventory');


-- ---------------------------------------------------------
-- 3. Accounting periods
-- ---------------------------------------------------------

CREATE TABLE accounting_periods (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    period_name VARCHAR(40) NOT NULL UNIQUE,

    start_date DATE NOT NULL,
    end_date DATE NOT NULL,

    status VARCHAR(12) NOT NULL DEFAULT 'OPEN'
        CHECK (status IN ('OPEN', 'CLOSED')),

    closed_at TIMESTAMPTZ,
    closed_by UUID
        REFERENCES app_users(id) ON DELETE RESTRICT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_accounting_period_dates
        CHECK (end_date >= start_date),

    CONSTRAINT ex_accounting_periods_no_overlap
        EXCLUDE USING gist (
            daterange(start_date, end_date, '[]') WITH &&
        ),

    CONSTRAINT chk_accounting_period_closure
        CHECK (
            (status = 'OPEN' AND closed_at IS NULL AND closed_by IS NULL)
            OR
            (status = 'CLOSED' AND closed_at IS NOT NULL AND closed_by IS NOT NULL)
        )
);

CREATE INDEX idx_accounting_periods_dates
    ON accounting_periods(start_date, end_date);

-- ---------------------------------------------------------
-- 4. Journal entries
-- ---------------------------------------------------------

CREATE TABLE journal_entries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    journal_number VARCHAR(40) NOT NULL UNIQUE,

    journal_date DATE NOT NULL,

    description VARCHAR(500) NOT NULL,

    status VARCHAR(10) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'POSTED')),

    accounting_period_id UUID NOT NULL
        REFERENCES accounting_periods(id) ON DELETE RESTRICT,

    source_type VARCHAR(60),
    source_id UUID,

    reversal_of_id UUID
        REFERENCES journal_entries(id) ON DELETE RESTRICT,

    created_by UUID NOT NULL
        REFERENCES app_users(id) ON DELETE RESTRICT,

    posted_by UUID
        REFERENCES app_users(id) ON DELETE RESTRICT,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    posted_at TIMESTAMPTZ,

    CONSTRAINT chk_journal_source_pair
        CHECK (
            (source_type IS NULL AND source_id IS NULL)
            OR
            (source_type IS NOT NULL AND source_id IS NOT NULL)
        ),

    CONSTRAINT chk_journal_reversal_not_self
        CHECK (reversal_of_id IS NULL OR reversal_of_id <> id),

    CONSTRAINT chk_journal_posting_metadata
        CHECK (
            (status = 'DRAFT' AND posted_at IS NULL AND posted_by IS NULL)
            OR
            (status = 'POSTED' AND posted_at IS NOT NULL AND posted_by IS NOT NULL)
        )
);

CREATE UNIQUE INDEX uq_journal_entries_source
    ON journal_entries(source_type, source_id)
    WHERE source_type IS NOT NULL AND source_id IS NOT NULL;

CREATE UNIQUE INDEX uq_journal_entries_reversal
    ON journal_entries(reversal_of_id)
    WHERE reversal_of_id IS NOT NULL;

CREATE INDEX idx_journal_entries_date_status
    ON journal_entries(journal_date, status);

CREATE INDEX idx_journal_entries_period
    ON journal_entries(accounting_period_id, journal_date);

-- ---------------------------------------------------------
-- 5. Journal lines
-- ---------------------------------------------------------

CREATE TABLE journal_lines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    journal_entry_id UUID NOT NULL
        REFERENCES journal_entries(id) ON DELETE RESTRICT,

    line_number INTEGER NOT NULL CHECK (line_number > 0),

    account_id UUID NOT NULL
        REFERENCES chart_of_accounts(id) ON DELETE RESTRICT,

    description VARCHAR(300),

    debit_amount NUMERIC(18,2) NOT NULL DEFAULT 0
        CHECK (debit_amount >= 0),

    credit_amount NUMERIC(18,2) NOT NULL DEFAULT 0
        CHECK (credit_amount >= 0),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_journal_line_number
        UNIQUE (journal_entry_id, line_number),

    CONSTRAINT chk_journal_line_one_side
        CHECK (
            (debit_amount > 0 AND credit_amount = 0)
            OR
            (credit_amount > 0 AND debit_amount = 0)
        )
);

CREATE INDEX idx_journal_lines_account
    ON journal_lines(account_id);

CREATE INDEX idx_journal_lines_entry
    ON journal_lines(journal_entry_id);

-- ---------------------------------------------------------
-- 6. Payment methods and ledger mappings
-- ---------------------------------------------------------

CREATE TABLE payment_methods (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

    method_code VARCHAR(30) NOT NULL UNIQUE,
    method_name VARCHAR(80) NOT NULL,

    settlement_account_id UUID NOT NULL
        REFERENCES chart_of_accounts(id) ON DELETE RESTRICT,

    active BOOLEAN NOT NULL DEFAULT TRUE,

    supports_gateway BOOLEAN NOT NULL DEFAULT FALSE,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_payment_methods_active
    ON payment_methods(active);

-- Preserve the six existing operational payment methods.
-- Settlement accounts can be changed later through authorised configuration.

INSERT INTO payment_methods (
    method_code, method_name, settlement_account_id
)
SELECT seed.method_code, seed.method_name, account.id
FROM (
    VALUES
        ('CASH', 'Cash', '1000'),
        ('BANK_TRANSFER', 'Bank Transfer', '1010'),
        ('UPI', 'UPI', '1020'),
        ('CARD', 'Card', '1030'),
        ('CHEQUE', 'Cheque', '1040'),
        ('OTHER', 'Other', '1050')
) AS seed(method_code, method_name, account_code)
JOIN chart_of_accounts account
    ON account.account_code = seed.account_code;


-- ---------------------------------------------------------
-- 7. Journal posting integrity
-- ---------------------------------------------------------

CREATE FUNCTION validate_journal_posting()
RETURNS TRIGGER AS $$
DECLARE
    total_debits NUMERIC(18,2);
    total_credits NUMERIC(18,2);
    line_count INTEGER;
    period_status VARCHAR(12);
    period_start DATE;
    period_end DATE;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'DRAFT' THEN
            RAISE EXCEPTION
                'Journal entries must be created as DRAFT.';
        END IF;

        RETURN NEW;
    END IF;

    IF OLD.status = 'POSTED' THEN
        RAISE EXCEPTION
            'Posted journal entries are immutable; create a reversal instead.';
    END IF;

    IF NEW.status = 'POSTED' AND OLD.status <> 'POSTED' THEN

        SELECT status, start_date, end_date
        INTO period_status, period_start, period_end
        FROM accounting_periods
        WHERE id = NEW.accounting_period_id
        FOR UPDATE;

        IF period_status IS DISTINCT FROM 'OPEN' THEN
            RAISE EXCEPTION
                'Journal cannot be posted into a closed or missing accounting period.';
        END IF;

        IF NEW.journal_date < period_start
           OR NEW.journal_date > period_end THEN
            RAISE EXCEPTION
                'Journal date % is outside accounting period % to %.',
                NEW.journal_date,
                period_start,
                period_end;
        END IF;

        SELECT
            COUNT(*),
            COALESCE(SUM(debit_amount), 0),
            COALESCE(SUM(credit_amount), 0)
        INTO
            line_count,
            total_debits,
            total_credits
        FROM journal_lines
        WHERE journal_entry_id = NEW.id;

        IF line_count < 2 THEN
            RAISE EXCEPTION
                'A journal entry requires at least two lines.';
        END IF;

        IF total_debits <= 0 OR total_debits <> total_credits THEN
            RAISE EXCEPTION
                'Journal entry is unbalanced. Debits: %, Credits: %.',
                total_debits,
                total_credits;
        END IF;

    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_validate_journal_posting
    BEFORE INSERT OR UPDATE ON journal_entries
    FOR EACH ROW
    EXECUTE FUNCTION validate_journal_posting();

-- Prevent mutation of lines belonging to posted journals.
CREATE FUNCTION prevent_posted_journal_line_mutation()
RETURNS TRIGGER AS $$
DECLARE
    target_entry_id UUID;
    entry_status VARCHAR(10);
BEGIN
    IF TG_OP = 'DELETE' THEN
        target_entry_id := OLD.journal_entry_id;
    ELSE
        target_entry_id := NEW.journal_entry_id;
    END IF;

    SELECT status
    INTO entry_status
    FROM journal_entries
    WHERE id = target_entry_id
    FOR UPDATE;

    IF entry_status = 'POSTED' THEN
        RAISE EXCEPTION
            'Lines of posted journal entries are immutable.';
    END IF;

    IF TG_OP = 'UPDATE'
       AND OLD.journal_entry_id <> NEW.journal_entry_id THEN

        RAISE EXCEPTION
            'Moving journal lines between entries is not allowed.';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_prevent_posted_journal_line_mutation
    BEFORE INSERT OR UPDATE OR DELETE ON journal_lines
    FOR EACH ROW
    EXECUTE FUNCTION prevent_posted_journal_line_mutation();

-- A posted journal header cannot be edited or deleted.
-- The only permitted transition is DRAFT -> POSTED.
CREATE FUNCTION protect_journal_entry_mutation()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'DRAFT' THEN
            RAISE EXCEPTION
                'Journal entries must be created as DRAFT.';
        END IF;
        RETURN NEW;
    END IF;

    IF TG_OP = 'DELETE' THEN
        IF OLD.status = 'POSTED' THEN
            RAISE EXCEPTION
                'Posted journal entries cannot be deleted.';
        END IF;
        RETURN OLD;
    END IF;

    IF OLD.status = 'POSTED' THEN
        RAISE EXCEPTION
            'Posted journal entries are immutable.';
    END IF;

    IF NEW.status = 'POSTED' THEN
        IF NEW.id IS DISTINCT FROM OLD.id
           OR NEW.journal_number IS DISTINCT FROM OLD.journal_number
           OR NEW.journal_date IS DISTINCT FROM OLD.journal_date
           OR NEW.description IS DISTINCT FROM OLD.description
           OR NEW.accounting_period_id IS DISTINCT FROM OLD.accounting_period_id
           OR NEW.source_type IS DISTINCT FROM OLD.source_type
           OR NEW.source_id IS DISTINCT FROM OLD.source_id
           OR NEW.reversal_of_id IS DISTINCT FROM OLD.reversal_of_id
           OR NEW.created_by IS DISTINCT FROM OLD.created_by
           OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
            RAISE EXCEPTION
                'Journal content cannot be changed during posting.';
        END IF;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_protect_journal_entry_mutation
    BEFORE INSERT OR UPDATE OR DELETE ON journal_entries
    FOR EACH ROW
    EXECUTE FUNCTION protect_journal_entry_mutation();

