package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.payables.dto.SupplierCreditApplicationRequest;
import com.hardwarestore.erp.payables.dto.SupplierCreditApplicationResponse;
import com.hardwarestore.erp.payables.dto.SupplierCreditBalanceResponse;
import com.hardwarestore.erp.payables.dto.SupplierCreditRefundRequest;
import com.hardwarestore.erp.payables.dto.SupplierCreditRefundResponse;
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierCredit;
import com.hardwarestore.erp.payables.entity.SupplierCreditApplication;
import com.hardwarestore.erp.payables.entity.SupplierCreditRefund;
import com.hardwarestore.erp.payables.repository.SupplierBillPaymentRepository;
import com.hardwarestore.erp.payables.repository.SupplierBillRepository;
import com.hardwarestore.erp.payables.repository.SupplierCreditApplicationRepository;
import com.hardwarestore.erp.payables.repository.SupplierCreditRefundRepository;
import com.hardwarestore.erp.payables.repository.SupplierCreditRepository;
import com.hardwarestore.erp.payment.service.PaymentAccountingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.time.LocalDate;
import java.time.ZoneId;

@Service
public class SupplierCreditSettlementService {

    private final SupplierCreditRepository creditRepository;
    private final SupplierCreditApplicationRepository applicationRepository;
    private final SupplierCreditRefundRepository refundRepository;
    private final SupplierBillRepository billRepository;
    private final SupplierBillPaymentRepository billPaymentRepository;
    private final AppUserRepository userRepository;
    private final PaymentAccountingService paymentAccountingService;

    public SupplierCreditSettlementService(
            SupplierCreditRepository creditRepository,
            SupplierCreditApplicationRepository applicationRepository,
            SupplierCreditRefundRepository refundRepository,
            SupplierBillRepository billRepository,
            SupplierBillPaymentRepository billPaymentRepository,
            AppUserRepository userRepository,
            PaymentAccountingService paymentAccountingService
    ) {
        this.creditRepository = creditRepository;
        this.applicationRepository = applicationRepository;
        this.refundRepository = refundRepository;
        this.billRepository = billRepository;
        this.billPaymentRepository = billPaymentRepository;
        this.userRepository = userRepository;
        this.paymentAccountingService = paymentAccountingService;
    }

    @Transactional
    public SupplierCreditApplicationResponse applyCredit(
            UUID creditId,
            SupplierCreditApplicationRequest request,
            String username
    ) {
        SupplierCredit credit = creditRepository.findByIdForUpdate(creditId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier credit not found: " + creditId
                ));

        BigDecimal amount = normalizeAmount(request.amount());

        SupplierCreditApplication existing = applicationRepository
                .findByIdempotencyKey(request.idempotencyKey())
                .orElse(null);

        if (existing != null) {
            if (!existing.getSupplierCredit().getId().equals(creditId)
                    || !existing.getSupplierBill().getId()
                    .equals(request.supplierBillId())
                    || existing.getAmount().compareTo(amount) != 0) {
                throw new ResourceConflictException(
                        "Idempotency key was already used for a different credit application"
                );
            }
            return toApplicationResponse(existing);
        }

        if (!"ISSUED".equals(credit.getStatus())) {
            throw new ResourceConflictException(
                    "Only issued supplier credits can be applied"
            );
        }

        SupplierBill bill = billRepository.findByIdForUpdate(
                        request.supplierBillId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier bill not found: " + request.supplierBillId()
                ));

        if (!"ISSUED".equals(bill.getStatus())) {
            throw new ResourceConflictException(
                    "Supplier credit can only be applied to issued bills"
            );
        }

        if (!credit.getSupplier().getId()
                .equals(bill.getSupplier().getId())) {
            throw new ResourceConflictException(
                    "Supplier credit and supplier bill must belong to the same supplier"
            );
        }

        BigDecimal availableCredit = availableCredit(credit.getId());

        if (amount.compareTo(availableCredit) > 0) {
            throw new ResourceConflictException(
                    "Application exceeds available supplier credit: "
                            + availableCredit
            );
        }

        BigDecimal cashPaid = money(
                billPaymentRepository.sumAmountBySupplierBillId(bill.getId())
        );

        BigDecimal previouslyCredited = money(
                applicationRepository.sumAppliedAmountByBillId(bill.getId())
        );

        BigDecimal outstanding = money(bill.getGrandTotal())
                .subtract(cashPaid)
                .subtract(previouslyCredited)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        if (amount.compareTo(outstanding) > 0) {
            throw new ResourceConflictException(
                    "Application exceeds supplier bill outstanding balance: "
                            + outstanding
            );
        }

        AppUser user = requireActiveUser(username);

        SupplierCreditApplication application =
                SupplierCreditApplication.create(
                        credit,
                        bill,
                        amount,
                        request.idempotencyKey(),
                        user
                );

        return toApplicationResponse(
                applicationRepository.saveAndFlush(application)
        );
    }

    @Transactional
    public SupplierCreditRefundResponse refundCredit(
            UUID creditId,
            SupplierCreditRefundRequest request,
            String username
    ) {
        SupplierCredit credit = creditRepository.findByIdForUpdate(creditId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier credit not found: " + creditId
                ));

        BigDecimal amount = normalizeAmount(request.amount());
        String reference = normalize(request.paymentReference());
        String note = normalize(request.note());

        SupplierCreditRefund existing = refundRepository
                .findByIdempotencyKey(request.idempotencyKey())
                .orElse(null);

        if (existing != null) {
            boolean sameRequest =
                    existing.getSupplierCredit().getId().equals(creditId)
                    && existing.getAmount().compareTo(amount) == 0
                    && existing.getPaymentMethod().equals(request.paymentMethod())
                    && equalNullable(existing.getPaymentReference(), reference)
                    && existing.getRefundedAt().equals(request.refundedAt())
                    && equalNullable(existing.getNote(), note);

            if (!sameRequest) {
                throw new ResourceConflictException(
                        "Idempotency key was already used for a different supplier credit refund"
                );
            }

            return toRefundResponse(existing);
        }

        LocalDate refundDate = request.refundedAt()
                .atZone(ZoneId.of("Asia/Kolkata"))
                .toLocalDate();

        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));

        if (refundDate.isAfter(today)) {
            throw new ResourceConflictException(
                    "Supplier credit refund date cannot be in the future."
            );
        }

        if (refundDate.isBefore(credit.getIssueDate())) {
            throw new ResourceConflictException(
                    "Supplier credit refund date cannot precede the credit issue date."
            );
        }

        if (!"ISSUED".equals(credit.getStatus())) {
            throw new ResourceConflictException(
                    "Only issued supplier credits can be refunded"
            );
        }

        BigDecimal availableCredit = availableCredit(credit.getId());

        if (amount.compareTo(availableCredit) > 0) {
            throw new ResourceConflictException(
                    "Refund exceeds available supplier credit: "
                            + availableCredit
            );
        }

        if (reference != null
                && refundRepository
                .existsBySupplierCreditIdAndPaymentReferenceIgnoreCase(
                        creditId, reference)) {
            throw new ResourceConflictException(
                    "Refund payment reference already exists for this supplier credit"
            );
        }

        AppUser user = requireActiveUser(username);

        SupplierCreditRefund refund = SupplierCreditRefund.create(
                credit,
                amount,
                request.paymentMethod(),
                reference,
                request.refundedAt(),
                note,
                request.idempotencyKey(),
                user
        );

        SupplierCreditRefund saved =
                refundRepository.saveAndFlush(refund);

        paymentAccountingService.postSupplierCreditRefund(saved);

        return toRefundResponse(saved);
    }

    @Transactional(readOnly = true)
    public SupplierCreditBalanceResponse getBalance(UUID creditId) {
        SupplierCredit credit = creditRepository.findById(creditId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Supplier credit not found: " + creditId
                ));

        BigDecimal applied = money(
                applicationRepository.sumAppliedAmountByCreditId(creditId)
        );

        BigDecimal refunded = money(
                refundRepository.sumRefundedAmountByCreditId(creditId)
        );

        BigDecimal available = money(credit.getGrandTotal())
                .subtract(applied)
                .subtract(refunded)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        return new SupplierCreditBalanceResponse(
                credit.getId(),
                credit.getCreditNumber(),
                credit.getSupplier().getId(),
                credit.getSupplier().getName(),
                money(credit.getGrandTotal()),
                applied,
                refunded,
                available
        );
    }

    @Transactional(readOnly = true)
    public List<SupplierCreditApplicationResponse> getApplications(
            UUID creditId
    ) {
        if (!creditRepository.existsById(creditId)) {
            throw new ResourceNotFoundException(
                    "Supplier credit not found: " + creditId
            );
        }

        return applicationRepository
                .findBySupplierCreditIdOrderByAppliedAtAsc(creditId)
                .stream()
                .map(this::toApplicationResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SupplierCreditRefundResponse> getRefunds(UUID creditId) {
        if (!creditRepository.existsById(creditId)) {
            throw new ResourceNotFoundException(
                    "Supplier credit not found: " + creditId
            );
        }

        return refundRepository
                .findBySupplierCreditIdOrderByRefundedAtAsc(creditId)
                .stream()
                .map(this::toRefundResponse)
                .toList();
    }

    private BigDecimal availableCredit(UUID creditId) {
        BigDecimal total = money(
                creditRepository.findById(creditId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Supplier credit not found: " + creditId
                        ))
                        .getGrandTotal()
        );

        BigDecimal applied = money(
                applicationRepository.sumAppliedAmountByCreditId(creditId)
        );

        BigDecimal refunded = money(
                refundRepository.sumRefundedAmountByCreditId(creditId)
        );

        return total.subtract(applied)
                .subtract(refunded)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private AppUser requireActiveUser(String username) {
        UUID userId;

        try {
            userId = UUID.fromString(username);
        } catch (IllegalArgumentException exception) {
            throw new ResourceConflictException(
                    "Authenticated user identity is invalid"
            );
        }

        AppUser user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"
                ));

        if (!user.isActive()) {
            throw new ResourceConflictException(
                    "Inactive users cannot settle supplier credits"
            );
        }

        return user;
    }

    private BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new ResourceConflictException(
                    "Amount must be greater than zero"
            );
        }

        try {
            return amount.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new ResourceConflictException(
                    "Amount cannot have more than two decimal places"
            );
        }
    }

    private BigDecimal money(BigDecimal amount) {
        return (amount == null ? BigDecimal.ZERO : amount)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean equalNullable(String first, String second) {
        return first == null ? second == null : first.equals(second);
    }

    private SupplierCreditApplicationResponse toApplicationResponse(
            SupplierCreditApplication application
    ) {
        return new SupplierCreditApplicationResponse(
                application.getId(),
                application.getSupplierCredit().getId(),
                application.getSupplierCredit().getCreditNumber(),
                application.getSupplierBill().getId(),
                application.getSupplierBill().getSupplierInvoiceNumber(),
                application.getAmount(),
                application.getIdempotencyKey(),
                application.getAppliedAt(),
                application.getAppliedBy().getId()
        );
    }

    private SupplierCreditRefundResponse toRefundResponse(
            SupplierCreditRefund refund
    ) {
        return new SupplierCreditRefundResponse(
                refund.getId(),
                refund.getSupplierCredit().getId(),
                refund.getSupplierCredit().getCreditNumber(),
                refund.getAmount(),
                refund.getPaymentMethod(),
                refund.getPaymentReference(),
                refund.getRefundedAt(),
                refund.getNote(),
                refund.getIdempotencyKey(),
                refund.getRecordedBy().getId()
        );
    }
}
