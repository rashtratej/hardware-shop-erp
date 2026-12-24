package com.hardwarestore.erp.accounting.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

@Service
public class JournalNumberService {

    private final JdbcTemplate jdbcTemplate;

    public JournalNumberService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public NumberedJournal next(LocalDate date) {

        if (date == null) {
            throw new IllegalArgumentException(
                    "Journal date is required for number generation."
            );
        }

        int startYear = date.getMonthValue() >= 4
                ? date.getYear()
                : date.getYear() - 1;

        String financialYear =
                startYear + "-" + (startYear + 1);

        Long sequence = jdbcTemplate.queryForObject("""
                INSERT INTO journal_number_counters(
                    financial_year,
                    last_number
                )
                VALUES (?, 1)
                ON CONFLICT (financial_year)
                DO UPDATE SET last_number =
                    journal_number_counters.last_number + 1
                RETURNING last_number
                """,
                Long.class,
                financialYear
        );

        if (sequence == null) {
            throw new IllegalStateException(
                    "Failed to generate journal number."
            );
        }

        String journalNumber = String.format(
                "JV/%d-%02d/%06d",
                startYear,
                (startYear + 1) % 100,
                sequence
        );

        return new NumberedJournal(
                financialYear,
                journalNumber
        );
    }

    public record NumberedJournal(
            String financialYear,
            String journalNumber
    ) {
    }
}
