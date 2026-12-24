package com.hardwarestore.erp.report.ap.service;

import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierBillPayment;
import com.hardwarestore.erp.payables.entity.SupplierCreditApplication;
import com.hardwarestore.erp.report.ap.dto.ApAgingResponse;
import com.hardwarestore.erp.report.ap.dto.SupplierStatementResponse;
import com.hardwarestore.erp.supplier.entity.Supplier;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;
import com.hardwarestore.erp.report.ap.dto.ApOverdueResponse;
import com.hardwarestore.erp.report.ap.dto.ApPaymentSummaryResponse;

@Service
public class ApReportService {

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final EntityManager entityManager;

    public ApReportService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public ApAgingResponse getAging() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        List<SupplierBill> bills = entityManager.createQuery(
                "select b from SupplierBill b " +
                "where b.status = 'ISSUED' " +
                "order by b.dueDate asc",
                SupplierBill.class
        ).getResultList();

        Map<UUID, MutableSupplierAging> supplierTotals =
                new LinkedHashMap<>();

        BigDecimal total = ZERO;
        BigDecimal current = ZERO;
        BigDecimal b1 = ZERO;
        BigDecimal b2 = ZERO;
        BigDecimal b3 = ZERO;
        BigDecimal b4 = ZERO;

        for (SupplierBill bill : bills) {
            BigDecimal paid = getPaid(bill.getId());
            BigDecimal credited = getCredited(bill.getId());
            BigDecimal outstanding = money(
                    bill.getGrandTotal()
                            .subtract(paid)
                            .subtract(credited)
                            .max(ZERO)
            );

            if (outstanding.signum() <= 0) {
                continue;
            }

            long overdueDays = Math.max(
                    0,
                    ChronoUnit.DAYS.between(bill.getDueDate(), today)
            );

            UUID supplierId = bill.getSupplier().getId();

            MutableSupplierAging row = supplierTotals.computeIfAbsent(
                    supplierId,
                    id -> new MutableSupplierAging(
                            id,
                            bill.getSupplier().getName()
                    )
            );

            row.outstanding = row.outstanding.add(outstanding);
            total = total.add(outstanding);

            switch (agingBucket(overdueDays)) {
                case 0 -> {
                    row.current = row.current.add(outstanding);
                    current = current.add(outstanding);
                }
                case 1 -> {
                    row.b1 = row.b1.add(outstanding);
                    b1 = b1.add(outstanding);
                }
                case 2 -> {
                    row.b2 = row.b2.add(outstanding);
                    b2 = b2.add(outstanding);
                }
                case 3 -> {
                    row.b3 = row.b3.add(outstanding);
                    b3 = b3.add(outstanding);
                }
                default -> {
                    row.b4 = row.b4.add(outstanding);
                    b4 = b4.add(outstanding);
                }
            }
        }

        List<ApAgingResponse.SupplierAging> suppliers =
                supplierTotals.values().stream()
                        .sorted((a, b) ->
                                b.outstanding.compareTo(a.outstanding))
                        .map(MutableSupplierAging::toResponse)
                        .toList();

        return new ApAgingResponse(
                money(total),
                money(current),
                money(b1),
                money(b2),
                money(b3),
                money(b4),
                suppliers
        );
    }

    @Transactional(readOnly = true)
    public SupplierStatementResponse getSupplierStatement(
            UUID supplierId,
            LocalDate from,
            LocalDate to) {

        LocalDate effectiveTo = to == null
                ? LocalDate.now(ZoneOffset.UTC)
                : to;

        if (from != null && from.isAfter(effectiveTo)) {
            throw new IllegalArgumentException(
                    "Statement start date must not be after end date"
            );
        }

        Supplier supplier = entityManager.find(Supplier.class, supplierId);
        if (supplier == null) {
            throw new jakarta.persistence.EntityNotFoundException(
                    "Supplier not found"
            );
        }

        Instant endExclusive = effectiveTo.plusDays(1)
                .atStartOfDay()
                .toInstant(ZoneOffset.UTC);

        List<SupplierBill> bills = entityManager.createQuery(
                "select b from SupplierBill b " +
                "where b.supplier.id = :supplierId " +
                "and b.status = 'ISSUED' " +
                "and b.billDate <= :to " +
                "order by b.billDate asc",
                SupplierBill.class
        )
        .setParameter("supplierId", supplierId)
        .setParameter("to", effectiveTo)
        .getResultList();

        List<SupplierBillPayment> payments = entityManager.createQuery(
                "select p from SupplierBillPayment p " +
                "join p.supplierBill b " +
                "where b.supplier.id = :supplierId " +
                "and b.status = 'ISSUED' " +
                "and p.paidAt < :endExclusive " +
                "order by p.paidAt asc",
                SupplierBillPayment.class
        )
        .setParameter("supplierId", supplierId)
        .setParameter("endExclusive", endExclusive)
        .getResultList();

        List<SupplierCreditApplication> applications =
                entityManager.createQuery(
                        "select a from SupplierCreditApplication a "
                                + "join a.supplierBill b "
                                + "where b.supplier.id = :supplierId "
                                + "and b.status = 'ISSUED' "
                                + "and a.appliedAt < :endExclusive "
                                + "order by a.appliedAt asc",
                        SupplierCreditApplication.class
                )
                .setParameter("supplierId", supplierId)
                .setParameter("endExclusive", endExclusive)
                .getResultList();

        BigDecimal opening = ZERO;
        BigDecimal totalBilled = ZERO;
        BigDecimal totalPaid = ZERO;
        BigDecimal totalCredited = ZERO;

        List<StatementEntry> entries = new ArrayList<>();

        for (SupplierBill bill : bills) {
            BigDecimal amount = money(bill.getGrandTotal());

            if (from != null && bill.getBillDate().isBefore(from)) {
                opening = opening.add(amount);
            } else {
                entries.add(new StatementEntry(
                        bill.getBillDate(),
                        0,
                        "BILL",
                        bill.getSupplierInvoiceNumber(),
                        amount,
                        ZERO
                ));
                totalBilled = totalBilled.add(amount);
            }
        }

        for (SupplierBillPayment payment : payments) {
            LocalDate paymentDate = payment.getPaidAt()
                    .atZone(ZoneOffset.UTC)
                    .toLocalDate();

            BigDecimal amount = money(payment.getAmount());

            if (from != null && paymentDate.isBefore(from)) {
                opening = opening.subtract(amount);
            } else {
                String reference = payment.getPaymentReference();

                if (reference == null || reference.isBlank()) {
                    reference = payment.getSupplierBill()
                            .getSupplierInvoiceNumber();
                }

                entries.add(new StatementEntry(
                        paymentDate,
                        1,
                        "PAYMENT",
                        reference,
                        ZERO,
                        amount
                ));
                totalPaid = totalPaid.add(amount);
            }
        }

        for (SupplierCreditApplication application : applications) {
            LocalDate applicationDate = application.getAppliedAt()
                    .atZone(ZoneOffset.UTC)
                    .toLocalDate();

            BigDecimal amount = money(application.getAmount());

            if (from != null && applicationDate.isBefore(from)) {
                opening = opening.subtract(amount);
            } else {
                entries.add(new StatementEntry(
                        applicationDate,
                        2,
                        "CREDIT_APPLIED",
                        application.getSupplierCredit().getCreditNumber(),
                        ZERO,
                        amount
                ));
                totalCredited = totalCredited.add(amount);
            }
        }

        entries.sort(
                Comparator.comparing(StatementEntry::date)
                        .thenComparingInt(StatementEntry::sortOrder)
        );

        BigDecimal runningBalance = money(opening);
        List<SupplierStatementResponse.StatementLine> lines =
                new ArrayList<>();

        for (StatementEntry entry : entries) {
            runningBalance = runningBalance
                    .add(entry.debit())
                    .subtract(entry.credit());

            lines.add(new SupplierStatementResponse.StatementLine(
                    entry.date(),
                    entry.type(),
                    entry.reference(),
                    money(entry.debit()),
                    money(entry.credit()),
                    money(runningBalance)
            ));
        }

        BigDecimal closing = money(
                runningBalance
        );

        return new SupplierStatementResponse(
                supplierId,
                supplier.getName(),
                from,
                effectiveTo,
                money(opening),
                money(totalBilled),
                money(totalPaid),
                money(totalCredited),
                closing,
                lines
        );
    }

    @Transactional(readOnly = true)
    public ApOverdueResponse getOverdueBills() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);

        List<SupplierBill> bills = entityManager.createQuery(
                        "select b from SupplierBill b " +
                                "where b.status = 'ISSUED' " +
                                "and b.dueDate < :today " +
                                "order by b.dueDate asc",
                        SupplierBill.class
                )
                .setParameter("today", today)
                .getResultList();

        List<ApOverdueResponse.OverdueBill> overdueBills =
                new ArrayList<>();

        BigDecimal totalOverdue = ZERO;

        for (SupplierBill bill : bills) {
            BigDecimal paid = money(getPaid(bill.getId()));
            BigDecimal billTotal = money(bill.getGrandTotal());

            BigDecimal credited = money(getCredited(bill.getId()));
            BigDecimal outstanding = money(
                    billTotal.subtract(paid).subtract(credited).max(ZERO)
            );

            if (outstanding.signum() <= 0) {
                continue;
            }

            long daysOverdue = ChronoUnit.DAYS.between(
                    bill.getDueDate(),
                    today
            );

            overdueBills.add(
                    new ApOverdueResponse.OverdueBill(
                            bill.getId(),
                            bill.getSupplier().getId(),
                            bill.getSupplier().getName(),
                            bill.getSupplierInvoiceNumber(),
                            bill.getBillDate(),
                            bill.getDueDate(),
                            daysOverdue,
                            billTotal,
                            paid,
                            credited,
                            outstanding
                    )
            );

            totalOverdue = totalOverdue.add(outstanding);
        }

        return new ApOverdueResponse(
                today,
                overdueBills.size(),
                money(totalOverdue),
                overdueBills
        );
    }

    @Transactional(readOnly = true)
    public ApPaymentSummaryResponse getPaymentSummary(
            LocalDate from,
            LocalDate to) {

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate effectiveTo = to == null ? today : to;
        LocalDate effectiveFrom = from == null
                ? effectiveTo.withDayOfMonth(1)
                : from;

        if (effectiveFrom.isAfter(effectiveTo)) {
            throw new IllegalArgumentException(
                    "Payment summary start date must not be after end date"
            );
        }

        Instant startInclusive = effectiveFrom
                .atStartOfDay()
                .toInstant(ZoneOffset.UTC);

        Instant endExclusive = effectiveTo
                .plusDays(1)
                .atStartOfDay()
                .toInstant(ZoneOffset.UTC);

        List<Object[]> rows = entityManager.createQuery(
                        "select p.paymentMethod, count(p), sum(p.amount) " +
                                "from SupplierBillPayment p " +
                                "join p.supplierBill b " +
                                "where b.status = 'ISSUED' " +
                                "and p.paidAt >= :startInclusive " +
                                "and p.paidAt < :endExclusive " +
                                "group by p.paymentMethod " +
                                "order by p.paymentMethod",
                        Object[].class
                )
                .setParameter("startInclusive", startInclusive)
                .setParameter("endExclusive", endExclusive)
                .getResultList();

        List<ApPaymentSummaryResponse.PaymentMethodSummary> methods =
                new ArrayList<>();

        long totalCount = 0;
        BigDecimal totalPaid = ZERO;

        for (Object[] row : rows) {
            String paymentMethod = (String) row[0];
            long count = ((Number) row[1]).longValue();

            BigDecimal amount = row[2] == null
                    ? ZERO
                    : money((BigDecimal) row[2]);

            methods.add(
                    new ApPaymentSummaryResponse.PaymentMethodSummary(
                            paymentMethod,
                            count,
                            amount
                    )
            );

            totalCount += count;
            totalPaid = totalPaid.add(amount);
        }

        return new ApPaymentSummaryResponse(
                effectiveFrom,
                effectiveTo,
                totalCount,
                money(totalPaid),
                methods
        );
    }



    static int agingBucket(long overdueDays) {
        long days = Math.max(0, overdueDays);

        if (days == 0) {
            return 0;
        }
        if (days <= 30) {
            return 1;
        }
        if (days <= 60) {
            return 2;
        }
        if (days <= 90) {
            return 3;
        }
        return 4;
    }

    private BigDecimal getPaid(UUID billId) {
        BigDecimal paid = entityManager.createQuery(
                "select coalesce(sum(p.amount), 0) " +
                "from SupplierBillPayment p " +
                "where p.supplierBill.id = :billId",
                BigDecimal.class
        )
        .setParameter("billId", billId)
        .getSingleResult();

        return paid == null ? ZERO : paid;
    }

    private BigDecimal getCredited(UUID billId) {
        BigDecimal credited = entityManager.createQuery(
                "select coalesce(sum(a.amount), 0) "
                        + "from SupplierCreditApplication a "
                        + "where a.supplierBill.id = :billId",
                BigDecimal.class
        )
        .setParameter("billId", billId)
        .getSingleResult();

        return credited == null ? ZERO : credited;
    }

    private BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private record StatementEntry(
            LocalDate date,
            int sortOrder,
            String type,
            String reference,
            BigDecimal debit,
            BigDecimal credit
    ) {}

    private static class MutableSupplierAging {
        private final UUID supplierId;
        private final String supplierName;
        private BigDecimal outstanding = ZERO;
        private BigDecimal current = ZERO;
        private BigDecimal b1 = ZERO;
        private BigDecimal b2 = ZERO;
        private BigDecimal b3 = ZERO;
        private BigDecimal b4 = ZERO;

        private MutableSupplierAging(
                UUID supplierId,
                String supplierName) {
            this.supplierId = supplierId;
            this.supplierName = supplierName;
        }

        private ApAgingResponse.SupplierAging toResponse() {
            return new ApAgingResponse.SupplierAging(
                    supplierId,
                    supplierName,
                    moneyValue(outstanding),
                    moneyValue(current),
                    moneyValue(b1),
                    moneyValue(b2),
                    moneyValue(b3),
                    moneyValue(b4)
            );
        }

        private BigDecimal moneyValue(BigDecimal value) {
            return value.setScale(2, RoundingMode.HALF_UP);
        }
    }
}
