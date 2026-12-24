-- Align supplier_returns.financial_year with the VARCHAR(9) JPA mapping.
ALTER TABLE supplier_returns
    ALTER COLUMN financial_year TYPE VARCHAR(9)
    USING rtrim(financial_year)::VARCHAR(9);
