ALTER TABLE invoices
    ALTER COLUMN seller_state_code_snapshot
    TYPE varchar(2)
    USING rtrim(seller_state_code_snapshot::text);
