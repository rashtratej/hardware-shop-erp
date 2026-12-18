package com.hardwarestore.erp.report.ar.service;

import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.invoice.entity.Invoice;
import com.hardwarestore.erp.report.ar.dto.ArAgingResponse;
import com.hardwarestore.erp.report.ar.dto.CustomerStatementResponse;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class ArReportService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");

    private final EntityManager entityManager;

    public ArReportService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public ArAgingResponse getAging() {
        LocalDate today = LocalDate.now(INDIA_ZONE);

        List<Invoice> invoices = entityManager.createQuery(
                "select i from Invoice i " +
                        "where i.documentStatus = 'ISSUED' " +
                        "order by i.dueDate asc",
                Invoice.class
        ).getResultList();

        Map<UUID, MutableCustomerAging> customerTotals =
                new LinkedHashMap<>();

        BigDecimal total = ZERO;
        BigDecimal current = ZERO;
        BigDecimal b1 = ZERO;
        BigDecimal b2 = ZERO;
        BigDecimal b3 = ZERO;
        BigDecimal b4 = ZERO;

        for (Invoice invoice : invoices) {
            BigDecimal outstanding = getOutstanding(invoice);

            if (outstanding.compareTo(ZERO) <= 0) {
                continue;
            }

            long daysPastDue = ChronoUnit.DAYS.between(
                    invoice.getDueDate(),
                    today
            );

            MutableCustomerAging row = customerTotals.computeIfAbsent(
                    invoice.getCustomer().getId(),
                    id -> new MutableCustomerAging(
                            id,
                            invoice.getCustomerNameSnapshot()
                    )
            );

            row.outstanding = row.outstanding.add(outstanding);
            total = total.add(outstanding);

            if (daysPastDue <= 0) {
                row.current = row.current.add(outstanding);
                current = current.add(outstanding);
            } else if (daysPastDue <= 30) {
                row.b1 = row.b1.add(outstanding);
                b1 = b1.add(outstanding);
            } else if (daysPastDue <= 60) {
                row.b2 = row.b2.add(outstanding);
                b2 = b2.add(outstanding);
            } else if (daysPastDue <= 90) {
                row.b3 = row.b3.add(outstanding);
                b3 = b3.add(outstanding);
            } else {
                row.b4 = row.b4.add(outstanding);
                b4 = b4.add(outstanding);
            }
        }

        List<ArAgingResponse.CustomerAging> customers =
                customerTotals.values().stream()
                        .sorted((a, b) ->
                                b.outstanding.compareTo(a.outstanding))
                        .map(MutableCustomerAging::toResponse)
                        .toList();

        return new ArAgingResponse(
                money(total),
                money(current),
                money(b1),
                money(b2),
                money(b3),
                money(b4),
                customers
        );
    }

    @Transactional(readOnly = true)
    public CustomerStatementResponse getCustomerStatement(UUID customerId) {
        Customer customer = entityManager.find(Customer.class, customerId);

        if (customer == null) {
            throw new jakarta.persistence.EntityNotFoundException(
                    "Customer not found"
            );
        }

        List<Invoice> invoices = entityManager.createQuery(
                        "select i from Invoice i " +
                                "where i.customer.id = :customerId " +
                                "and i.documentStatus = 'ISSUED' " +
                                "order by i.invoiceDate asc",
                        Invoice.class
                )
                .setParameter("customerId", customerId)
                .getResultList();

        BigDecimal totalInvoiced = ZERO;
        BigDecimal totalPaid = ZERO;
        BigDecimal totalCredited = ZERO;
        BigDecimal outstandingTotal = ZERO;

        List<CustomerStatementResponse.StatementLine> lines =
                new ArrayList<>();

        for (Invoice invoice : invoices) {
            BigDecimal paid = money(getPaid(invoice.getId()));
            BigDecimal credited = money(getCredited(invoice.getId()));
            BigDecimal outstanding = outstanding(invoice, paid, credited);

            totalInvoiced = totalInvoiced.add(invoice.getGrandTotal());
            totalPaid = totalPaid.add(paid);
            totalCredited = totalCredited.add(credited);
            outstandingTotal = outstandingTotal.add(outstanding);

            lines.add(new CustomerStatementResponse.StatementLine(
                    invoice.getId(),
                    invoice.getInvoiceNumber(),
                    invoice.getInvoiceDate()
                            .atZone(INDIA_ZONE)
                            .toLocalDate(),
                    invoice.getDueDate(),
                    money(invoice.getGrandTotal()),
                    paid,
                    credited,
                    outstanding,
                    invoice.getDocumentStatus()
            ));
        }

        return new CustomerStatementResponse(
                customerId,
                customer.getName(),
                money(totalInvoiced),
                money(totalPaid),
                money(totalCredited),
                money(outstandingTotal),
                lines
        );
    }

    private BigDecimal getOutstanding(Invoice invoice) {
        return outstanding(
                invoice,
                getPaid(invoice.getId()),
                getCredited(invoice.getId())
        );
    }

    private BigDecimal outstanding(
            Invoice invoice,
            BigDecimal paid,
            BigDecimal credited
    ) {
        return money(
                invoice.getGrandTotal()
                        .subtract(paid)
                        .subtract(credited)
                        .max(ZERO)
        );
    }

    private BigDecimal getPaid(UUID invoiceId) {
        BigDecimal paid = entityManager.createQuery(
                        "select coalesce(sum(p.amount), 0) " +
                                "from InvoicePayment p where p.invoice.id = :invoiceId",
                        BigDecimal.class
                )
                .setParameter("invoiceId", invoiceId)
                .getSingleResult();

        BigDecimal allocated = entityManager.createQuery(
                        "select coalesce(sum(a.amount), 0) " +
                                "from PaymentAllocation a where a.invoice.id = :invoiceId",
                        BigDecimal.class
                )
                .setParameter("invoiceId", invoiceId)
                .getSingleResult();

        return (paid == null ? ZERO : paid)
                .add(allocated == null ? ZERO : allocated);
    }

    private BigDecimal getCredited(UUID invoiceId) {
        BigDecimal credited = entityManager.createQuery(
                        "select coalesce(sum(a.amount), 0) " +
                                "from CreditNoteApplication a " +
                                "where a.invoice.id = :invoiceId",
                        BigDecimal.class
                )
                .setParameter("invoiceId", invoiceId)
                .getSingleResult();

        return credited == null ? ZERO : credited;
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static class MutableCustomerAging {
        private final UUID customerId;
        private final String customerName;

        private BigDecimal outstanding = ZERO;
        private BigDecimal current = ZERO;
        private BigDecimal b1 = ZERO;
        private BigDecimal b2 = ZERO;
        private BigDecimal b3 = ZERO;
        private BigDecimal b4 = ZERO;

        private MutableCustomerAging(UUID customerId, String customerName) {
            this.customerId = customerId;
            this.customerName = customerName;
        }

        private ArAgingResponse.CustomerAging toResponse() {
            return new ArAgingResponse.CustomerAging(
                    customerId,
                    customerName,
                    money(outstanding),
                    money(current),
                    money(b1),
                    money(b2),
                    money(b3),
                    money(b4)
            );
        }

        private BigDecimal money(BigDecimal value) {
            return value.setScale(2, RoundingMode.HALF_UP);
        }
    }
}