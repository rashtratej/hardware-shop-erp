ALTER TABLE invoices
    ALTER COLUMN customer_gstin_snapshot
    TYPE varchar(15)
    USING rtrim(customer_gstin_snapshot::text);
