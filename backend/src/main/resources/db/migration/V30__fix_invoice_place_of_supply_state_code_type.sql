ALTER TABLE invoices
    ALTER COLUMN place_of_supply_state_code
    TYPE varchar(2)
    USING rtrim(place_of_supply_state_code::text);
