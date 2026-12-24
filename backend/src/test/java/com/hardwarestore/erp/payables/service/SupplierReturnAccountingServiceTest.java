package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.accounting.dto.AddJournalLineRequest;
import com.hardwarestore.erp.accounting.dto.CreateJournalRequest;
import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.entity.ChartOfAccount;
import com.hardwarestore.erp.accounting.entity.ShopSettings;
import com.hardwarestore.erp.accounting.repository.ChartOfAccountRepository;
import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.payables.entity.SupplierReturn;
import com.hardwarestore.erp.payables.entity.SupplierReturnLine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupplierReturnAccountingServiceTest {

    @Mock
    private ShopSettingsRepository settingsRepository;

    @Mock
    private ChartOfAccountRepository accountRepository;

    @Mock
    private JournalEntryService journalService;

    @Mock
    private ShopSettings settings;

    private SupplierReturnAccountingService service;

    private UUID returnId;
    private UUID creatorId;
    private UUID approverId;
    private UUID journalId;

    private final Map<String, UUID> accountIds = new HashMap<>();

    @BeforeEach
    void setUp() {
        service = new SupplierReturnAccountingService(
                settingsRepository,
                accountRepository,
                journalService);

        returnId = UUID.randomUUID();
        creatorId = UUID.randomUUID();
        approverId = UUID.randomUUID();
        journalId = UUID.randomUUID();

        accountIds.clear();

        lenient().when(settingsRepository.findSingletonForUpdate())
                .thenReturn(Optional.of(settings));

        lenient().when(settings.isAccountingEnabled()).thenReturn(true);

        lenient().when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 1, 1));

        JournalEntryResponse journal = mock(JournalEntryResponse.class);
        lenient().when(journal.id()).thenReturn(journalId);

        lenient().when(journalService.createDraft(
                any(CreateJournalRequest.class),
                any(UUID.class)))
                .thenReturn(journal);
    }

    @Test
    void postsUnbilledReturnWithPositivePurchasePriceVariance() {
        SupplierReturn supplierReturn = returnEntity("0.00");



        stubAccounts("2100", "1200", "5010");

        List<SupplierReturnLine> lines = List.of(
                line("100.00", "90.00", "0.00",
                        "0.00", "0.00", "0.00"));

        stubHeaderTotals(supplierReturn, lines);

        service.postSupplierReturn(supplierReturn, lines, approverId);

        List<AddJournalLineRequest> journalLines = captureLines(3);

        assertLine(journalLines.get(0), "2100", "100.00", "0.00");
        assertLine(journalLines.get(1), "1200", "0.00", "90.00");
        assertLine(journalLines.get(2), "5010", "0.00", "10.00");

        assertBalanced(journalLines);
        verifyJournalHeader(supplierReturn);
        verify(journalService).post(journalId, approverId);
    }

    @Test
    void postsUnbilledReturnWithNegativePurchasePriceVariance() {
        SupplierReturn supplierReturn = returnEntity("0.00");

        stubAccounts("2100", "1200", "5010");

        List<SupplierReturnLine> lines = List.of(
                line("90.00", "100.00", "0.00",
                        "0.00", "0.00", "0.00"));

        stubHeaderTotals(supplierReturn, lines);

        service.postSupplierReturn(supplierReturn, lines, approverId);

        List<AddJournalLineRequest> journalLines = captureLines(3);

        assertLine(journalLines.get(0), "2100", "90.00", "0.00");
        assertLine(journalLines.get(1), "1200", "0.00", "100.00");
        assertLine(journalLines.get(2), "5010", "10.00", "0.00");

        assertBalanced(journalLines);
    }

    @Test
    void postsBilledIntraStateReturnWithCgstAndSgstReversal() {
        SupplierReturn supplierReturn = returnEntity("118.00");

        stubAccounts("2000", "1200", "1300", "1310", "5010");

        List<SupplierReturnLine> lines = List.of(
                line("0.00", "90.00", "100.00",
                        "9.00", "9.00", "0.00"));

        stubHeaderTotals(supplierReturn, lines);

        service.postSupplierReturn(supplierReturn, lines, approverId);

        List<AddJournalLineRequest> journalLines = captureLines(5);

        assertLine(journalLines.get(0), "2000", "118.00", "0.00");
        assertLine(journalLines.get(1), "1200", "0.00", "90.00");
        assertLine(journalLines.get(2), "1300", "0.00", "9.00");
        assertLine(journalLines.get(3), "1310", "0.00", "9.00");
        assertLine(journalLines.get(4), "5010", "0.00", "10.00");

        assertBalanced(journalLines);
    }

    @Test
    void postsBilledInterStateReturnUsingIgstOnly() {
        SupplierReturn supplierReturn = returnEntity("118.00");

        stubAccounts("2000", "1200", "1320");

        List<SupplierReturnLine> lines = List.of(
                line("0.00", "100.00", "100.00",
                        "0.00", "0.00", "18.00"));

        stubHeaderTotals(supplierReturn, lines);

        service.postSupplierReturn(supplierReturn, lines, approverId);

        List<AddJournalLineRequest> journalLines = captureLines(3);

        assertLine(journalLines.get(0), "2000", "118.00", "0.00");
        assertLine(journalLines.get(1), "1200", "0.00", "100.00");
        assertLine(journalLines.get(2), "1320", "0.00", "18.00");

        assertBalanced(journalLines);

        verify(accountRepository, never()).findByAccountCode("1300");
        verify(accountRepository, never()).findByAccountCode("1310");
    }

    @Test
    void postsMixedBilledAndUnbilledReturnAsOneBalancedJournal() {
        SupplierReturn supplierReturn = returnEntity("118.00");

        stubAccounts("2100", "2000", "1200", "1300", "1310", "5010");

        List<SupplierReturnLine> lines = List.of(
                line("100.00", "90.00", "0.00",
                        "0.00", "0.00", "0.00"),
                line("0.00", "90.00", "100.00",
                        "9.00", "9.00", "0.00"));

        stubHeaderTotals(supplierReturn, lines);

        service.postSupplierReturn(supplierReturn, lines, approverId);

        List<AddJournalLineRequest> journalLines = captureLines(6);

        assertLine(journalLines.get(0), "2100", "100.00", "0.00");
        assertLine(journalLines.get(1), "2000", "118.00", "0.00");
        assertLine(journalLines.get(2), "1200", "0.00", "180.00");
        assertLine(journalLines.get(3), "1300", "0.00", "9.00");
        assertLine(journalLines.get(4), "1310", "0.00", "9.00");
        assertLine(journalLines.get(5), "5010", "0.00", "20.00");

        assertBalanced(journalLines);
    }

    @Test
    void postsZeroGrniReturnWithPositiveInventoryValue() {
        SupplierReturn supplierReturn = returnEntity("0.00");

        stubAccounts("1200", "5010");

        List<SupplierReturnLine> lines = List.of(
                line("0.00", "50.00", "0.00",
                        "0.00", "0.00", "0.00"));

        stubHeaderTotals(supplierReturn, lines);

        service.postSupplierReturn(supplierReturn, lines, approverId);

        List<AddJournalLineRequest> journalLines = captureLines(2);

        assertLine(journalLines.get(0), "1200", "0.00", "50.00");
        assertLine(journalLines.get(1), "5010", "50.00", "0.00");

        assertBalanced(journalLines);
    }

    @Test
    void skipsJournalWhenAccountingIsDisabled() {
        when(settings.isAccountingEnabled()).thenReturn(false);

        service.postSupplierReturn(
                returnEntity("118.00"),
                List.of(line("0.00", "100.00", "100.00",
                        "9.00", "9.00", "0.00")),
                approverId);

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void skipsReturnBeforeAccountingGoLiveDate() {
        when(settings.getAccountingGoLiveDate())
                .thenReturn(LocalDate.of(2026, 12, 23));

        service.postSupplierReturn(
                returnEntity("118.00", LocalDate.of(2026, 12, 22)),
                List.of(line("0.00", "100.00", "100.00",
                        "9.00", "9.00", "0.00")),
                approverId);

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void rejectsMissingGoLiveDateWhenAccountingIsEnabled() {
        when(settings.getAccountingGoLiveDate()).thenReturn(null);

        assertThrows(
                ResourceConflictException.class,
                () -> service.postSupplierReturn(
                        returnEntity("0.00"),
                        List.of(line("0.00", "0.00", "0.00",
                                "0.00", "0.00", "0.00")),
                        approverId));

        verifyNoInteractions(journalService);
    }

    @Test
    void rejectsCreditTotalThatDoesNotMatchReturnLines() {
        SupplierReturn supplierReturn = returnEntity("118.00");

        List<SupplierReturnLine> lines = List.of(
                line("0.00", "100.00", "100.00",
                        "9.00", "9.00", "0.00")
        );

        stubHeaderTotals(supplierReturn, lines);

        when(supplierReturn.getCreditTotal())
                .thenReturn(new BigDecimal("119.00"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.postSupplierReturn(
                        supplierReturn,
                        lines,
                        approverId));

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void rejectsGrniHeaderMismatch() {
        assertHeaderMismatch(
                supplierReturn -> when(supplierReturn.getGrniReversalTotal())
                        .thenReturn(new BigDecimal("101.00"))
        );
    }

    @Test
    void rejectsInventoryHeaderMismatch() {
        assertHeaderMismatch(
                supplierReturn -> when(supplierReturn.getInventoryValueTotal())
                        .thenReturn(new BigDecimal("91.00"))
        );
    }

    @Test
    void rejectsTaxableCreditHeaderMismatch() {
        assertHeaderMismatch(
                supplierReturn -> when(supplierReturn.getTaxableCreditTotal())
                        .thenReturn(new BigDecimal("1.00"))
        );
    }

    @Test
    void rejectsCgstHeaderMismatch() {
        assertHeaderMismatch(
                supplierReturn -> when(supplierReturn.getCgstCreditTotal())
                        .thenReturn(new BigDecimal("1.00"))
        );
    }

    @Test
    void rejectsSgstHeaderMismatch() {
        assertHeaderMismatch(
                supplierReturn -> when(supplierReturn.getSgstCreditTotal())
                        .thenReturn(new BigDecimal("1.00"))
        );
    }

    @Test
    void rejectsIgstHeaderMismatch() {
        assertHeaderMismatch(
                supplierReturn -> when(supplierReturn.getIgstCreditTotal())
                        .thenReturn(new BigDecimal("1.00"))
        );
    }

    private void assertHeaderMismatch(
            java.util.function.Consumer<SupplierReturn> corruptHeader
    ) {
        SupplierReturn supplierReturn = returnEntity("0.00");

        List<SupplierReturnLine> lines = List.of(
                line("100.00", "90.00", "0.00",
                        "0.00", "0.00", "0.00")
        );

        stubHeaderTotals(supplierReturn, lines);
        corruptHeader.accept(supplierReturn);

        assertThrows(
                ResourceConflictException.class,
                () -> service.postSupplierReturn(
                        supplierReturn,
                        lines,
                        approverId
                )
        );

        verifyNoInteractions(accountRepository, journalService);
    }

    @Test
    void rejectsMissingRequiredAccountingAccount() {
        SupplierReturn supplierReturn = returnEntity("0.00");

        when(accountRepository.findByAccountCode("2100"))
                .thenReturn(Optional.empty());

        List<SupplierReturnLine> lines = List.of(
                line("100.00", "90.00", "0.00",
                        "0.00", "0.00", "0.00")
        );

        stubHeaderTotals(supplierReturn, lines);

        assertThrows(
                ResourceNotFoundException.class,
                () -> service.postSupplierReturn(
                        supplierReturn,
                        lines,
                        approverId));

        verify(journalService, never()).createDraft(any(), any());
    }

    private SupplierReturn returnEntity(String creditTotal) {
        return returnEntity(creditTotal, LocalDate.of(2026, 12, 22));
    }

    private SupplierReturn returnEntity(
            String creditTotal,
            LocalDate returnDate) {

        AppUser creator = mock(AppUser.class);
        when(creator.getId()).thenReturn(creatorId);

        SupplierReturn supplierReturn = mock(SupplierReturn.class);

        when(supplierReturn.getId()).thenReturn(returnId);
        when(supplierReturn.getReturnNumber()).thenReturn("SPR/2026-27/000001");
        when(supplierReturn.getReturnDate()).thenReturn(returnDate);
        when(supplierReturn.getCreatedBy()).thenReturn(creator);
        when(supplierReturn.getCreditTotal()).thenReturn(new BigDecimal(creditTotal));

        return supplierReturn;
    }

    private SupplierReturnLine line(
            String grni,
            String inventory,
            String taxable,
            String cgst,
            String sgst,
            String igst) {

        SupplierReturnLine line = mock(SupplierReturnLine.class);

        when(line.getGrniReversalAmount()).thenReturn(new BigDecimal(grni));
        when(line.getInventoryValue()).thenReturn(new BigDecimal(inventory));
        when(line.getTaxableCreditAmount()).thenReturn(new BigDecimal(taxable));
        when(line.getCgstCreditAmount()).thenReturn(new BigDecimal(cgst));
        when(line.getSgstCreditAmount()).thenReturn(new BigDecimal(sgst));
        when(line.getIgstCreditAmount()).thenReturn(new BigDecimal(igst));

        return line;
    }

    private void stubHeaderTotals(
            SupplierReturn supplierReturn,
            List<SupplierReturnLine> lines
    ) {
        BigDecimal grni = sum(lines, SupplierReturnLine::getGrniReversalAmount);
        BigDecimal inventory = sum(lines, SupplierReturnLine::getInventoryValue);
        BigDecimal taxable = sum(lines, SupplierReturnLine::getTaxableCreditAmount);
        BigDecimal cgst = sum(lines, SupplierReturnLine::getCgstCreditAmount);
        BigDecimal sgst = sum(lines, SupplierReturnLine::getSgstCreditAmount);
        BigDecimal igst = sum(lines, SupplierReturnLine::getIgstCreditAmount);

        when(supplierReturn.getGrniReversalTotal()).thenReturn(grni);
        when(supplierReturn.getInventoryValueTotal()).thenReturn(inventory);
        when(supplierReturn.getTaxableCreditTotal()).thenReturn(taxable);
        when(supplierReturn.getCgstCreditTotal()).thenReturn(cgst);
        when(supplierReturn.getSgstCreditTotal()).thenReturn(sgst);
        when(supplierReturn.getIgstCreditTotal()).thenReturn(igst);

        when(supplierReturn.getCreditTotal())
                .thenReturn(taxable.add(cgst).add(sgst).add(igst));
    }

    private BigDecimal sum(
            List<SupplierReturnLine> lines,
            Function<SupplierReturnLine, BigDecimal> getter
    ) {
        return lines.stream()
                .map(getter)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2);
    }

    private void stubAccounts(String... codes) {
        for (String code : codes) {
            ChartOfAccount account = mock(ChartOfAccount.class);
            UUID id = UUID.randomUUID();

            lenient().when(account.getId()).thenReturn(id);
            lenient().when(account.isActive()).thenReturn(true);

            lenient().when(accountRepository.findByAccountCode(code))
                    .thenReturn(Optional.of(account));

            accountIds.put(code, id);
        }
    }

    private List<AddJournalLineRequest> captureLines(int expectedCount) {
        ArgumentCaptor<AddJournalLineRequest> captor =
                ArgumentCaptor.forClass(AddJournalLineRequest.class);

        verify(journalService, times(expectedCount))
                .addLine(eq(journalId), captor.capture());

        return captor.getAllValues();
    }

    private void assertLine(
            AddJournalLineRequest line,
            String accountCode,
            String debit,
            String credit) {

        assertEquals(accountIds.get(accountCode), line.accountId());

        assertEquals(
                0,
                new BigDecimal(debit).compareTo(line.debitAmount()));

        assertEquals(
                0,
                new BigDecimal(credit).compareTo(line.creditAmount()));
    }

    private void assertBalanced(List<AddJournalLineRequest> lines) {
        BigDecimal debits = lines.stream()
                .map(AddJournalLineRequest::debitAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal credits = lines.stream()
                .map(AddJournalLineRequest::creditAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertEquals(
                0,
                debits.compareTo(credits),
                "Journal debits and credits must balance.");
    }

    private void verifyJournalHeader(SupplierReturn supplierReturn) {
        ArgumentCaptor<CreateJournalRequest> captor =
                ArgumentCaptor.forClass(CreateJournalRequest.class);

        verify(journalService).createDraft(captor.capture(), eq(creatorId));

        CreateJournalRequest request = captor.getValue();

        assertEquals(supplierReturn.getReturnDate(), request.journalDate());
        assertEquals("SUPPLIER_RETURN", request.sourceType());
        assertEquals(returnId, request.sourceId());
    }
}
