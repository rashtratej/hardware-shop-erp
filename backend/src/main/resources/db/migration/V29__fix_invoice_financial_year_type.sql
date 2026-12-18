ALTER TABLE invoices
    ALTER COLUMN financial_year
    TYPE varchar(9)
    USING rtrim(financial_year::text);
