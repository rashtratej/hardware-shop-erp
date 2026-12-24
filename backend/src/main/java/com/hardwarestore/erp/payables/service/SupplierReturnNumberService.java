package com.hardwarestore.erp.payables.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class SupplierReturnNumberService {

    private final JdbcTemplate jdbcTemplate;

    public SupplierReturnNumberService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public NumberedDocument nextSupplierReturn(LocalDate date) {
        return next(
                date,
                "supplier_return_number_counters",
                "SPR"
        );
    }

    public NumberedDocument nextSupplierCredit(LocalDate date) {
        return next(
                date,
                "supplier_credit_number_counters",
                "SCN"
        );
    }

    private NumberedDocument next(
            LocalDate date,
            String tableName,
            String prefix
    ) {
        int startYear = date.getMonthValue() >= 4
                ? date.getYear()
                : date.getYear() - 1;

        String financialYear = startYear + "-" + (startYear + 1);

        Long sequence = jdbcTemplate.queryForObject(
                """
                INSERT INTO %s(financial_year, last_number)
                VALUES (?, 1)
                ON CONFLICT (financial_year)
                DO UPDATE SET last_number = %s.last_number + 1
                RETURNING last_number
                """.formatted(tableName, tableName),
                Long.class,
                financialYear
        );

        String number = String.format(
                "%s/%d-%02d/%06d",
                prefix,
                startYear,
                (startYear + 1) % 100,
                sequence
        );

        return new NumberedDocument(
                financialYear,
                number
        );
    }

    public record NumberedDocument(
            String financialYear,
            String documentNumber
    ) {}
}
