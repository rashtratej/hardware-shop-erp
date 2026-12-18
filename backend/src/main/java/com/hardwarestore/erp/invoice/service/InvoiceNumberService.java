package com.hardwarestore.erp.invoice.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class InvoiceNumberService {

    private final JdbcTemplate jdbcTemplate;

    public InvoiceNumberService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public NumberedInvoice next(LocalDate date) {
        int startYear = date.getMonthValue() >= 4
                ? date.getYear()
                : date.getYear() - 1;

        String financialYear = startYear + "-" + (startYear + 1);

        Long sequence = jdbcTemplate.queryForObject("""
                INSERT INTO invoice_number_counters(financial_year, last_number)
                VALUES (?, 1)
                ON CONFLICT (financial_year)
                DO UPDATE SET last_number =
                    invoice_number_counters.last_number + 1
                RETURNING last_number
                """, Long.class, financialYear);

        String invoiceNumber = String.format(
                "INV/%d-%02d/%06d",
                startYear,
                (startYear + 1) % 100,
                sequence
        );

        return new NumberedInvoice(financialYear, invoiceNumber);
    }

    public record NumberedInvoice(
            String financialYear,
            String invoiceNumber
    ) {}
}
