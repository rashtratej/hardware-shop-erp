package com.hardwarestore.erp.warehouse.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class StockTransferNumberService {

    private final JdbcTemplate jdbcTemplate;

    public StockTransferNumberService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public NumberedTransfer next(LocalDate date) {
        int startYear = date.getMonthValue() >= 4
                ? date.getYear()
                : date.getYear() - 1;

        String financialYear = startYear + "-" + (startYear + 1);

        Long sequence = jdbcTemplate.queryForObject(
                """
                INSERT INTO stock_transfer_number_counters(
                    financial_year,
                    last_number
                )
                VALUES (?, 1)
                ON CONFLICT (financial_year)
                DO UPDATE SET last_number =
                    stock_transfer_number_counters.last_number + 1
                RETURNING last_number
                """,
                Long.class,
                financialYear
        );

        String transferNumber = String.format(
                "ST/%d-%02d/%06d",
                startYear,
                (startYear + 1) % 100,
                sequence
        );

        return new NumberedTransfer(financialYear, transferNumber);
    }

    public record NumberedTransfer(
            String financialYear,
            String transferNumber
    ) {}
}
