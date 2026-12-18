ALTER TABLE invoices
    ALTER COLUMN seller_gstin_snapshot
    TYPE varchar(15)
    USING rtrim(seller_gstin_snapshot::text);
