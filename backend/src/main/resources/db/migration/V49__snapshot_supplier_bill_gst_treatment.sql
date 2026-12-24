ALTER TABLE supplier_bills
    ADD COLUMN gst_treatment VARCHAR(20);

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM supplier_bills
        WHERE status = 'ISSUED'
          AND tax_total > 0
    ) THEN
        IF (SELECT COUNT(*) FROM shop_settings) <> 1 THEN
            RAISE EXCEPTION
                'Expected exactly one shop_settings row to backfill taxable issued supplier bills';
        END IF;

        IF EXISTS (
            SELECT 1
            FROM supplier_bills bill
            JOIN suppliers supplier ON supplier.id = bill.supplier_id
            CROSS JOIN shop_settings settings
            WHERE bill.status = 'ISSUED'
              AND bill.tax_total > 0
              AND (
                  settings.state_code IS NULL
                  OR btrim(settings.state_code::text) !~ '^[0-9]{2}$'
                  OR supplier.state_code IS NULL
                  OR btrim(supplier.state_code) !~ '^[0-9]{2}$'
              )
        ) THEN
            RAISE EXCEPTION
                'Cannot backfill taxable issued supplier bills: shop or supplier state code is missing or invalid';
        END IF;
    END IF;
END $$;

UPDATE supplier_bills bill
SET gst_treatment = CASE
    WHEN bill.tax_total = 0 THEN 'NOT_APPLICABLE'
    WHEN btrim(settings.state_code::text) = btrim(supplier.state_code)
        THEN 'INTRA_STATE'
    ELSE 'INTER_STATE'
END
FROM suppliers supplier
LEFT JOIN shop_settings settings ON TRUE
WHERE bill.supplier_id = supplier.id
  AND bill.status = 'ISSUED';

ALTER TABLE supplier_bills
    ADD CONSTRAINT chk_supplier_bill_gst_treatment
    CHECK (
        (
            status = 'ISSUED'
            AND gst_treatment IN (
                'INTRA_STATE',
                'INTER_STATE',
                'NOT_APPLICABLE'
            )
        )
        OR
        (
            status <> 'ISSUED'
            AND gst_treatment IS NULL
        )
    );
