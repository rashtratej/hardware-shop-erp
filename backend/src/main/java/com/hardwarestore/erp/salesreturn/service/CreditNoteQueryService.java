package com.hardwarestore.erp.salesreturn.service;

import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteBalanceResponse;
import com.hardwarestore.erp.salesreturn.dto.CreditNoteResponse;
import com.hardwarestore.erp.salesreturn.entity.CreditNote;
import com.hardwarestore.erp.salesreturn.entity.CreditNoteLine;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteLineRepository;
import com.hardwarestore.erp.salesreturn.repository.CreditNoteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class CreditNoteQueryService {

    private final CreditNoteRepository creditNoteRepository;
    private final CreditNoteLineRepository creditNoteLineRepository;
    private final CreditNoteSettlementService settlementService;

    public CreditNoteQueryService(
            CreditNoteRepository creditNoteRepository,
            CreditNoteLineRepository creditNoteLineRepository,
            CreditNoteSettlementService settlementService
    ) {
        this.creditNoteRepository = creditNoteRepository;
        this.creditNoteLineRepository = creditNoteLineRepository;
        this.settlementService = settlementService;
    }

    @Transactional(readOnly = true)
    public List<CreditNoteResponse> getCreditNotes() {
        return creditNoteRepository.findAllByOrderByIssueDateDesc()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public CreditNoteResponse getCreditNote(UUID id) {
        CreditNote note = creditNoteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Credit note not found: " + id));

        return toResponse(note);
    }

    private CreditNoteResponse toResponse(CreditNote note) {
        List<CreditNoteLine> lines =
                creditNoteLineRepository.findByCreditNoteIdOrderByCreatedAtAsc(
                        note.getId());

        List<CreditNoteResponse.CreditNoteLineResponse> lineResponses =
                lines.stream()
                        .map(line -> new CreditNoteResponse.CreditNoteLineResponse(
                                line.getId(),
                                line.getInvoiceLine().getId(),
                                line.getProduct().getId(),
                                line.getSkuSnapshot(),
                                line.getProductNameSnapshot(),
                                line.getHsnCodeSnapshot(),
                                line.getUomCodeSnapshot(),
                                line.getQuantity(),
                                line.getUnitSalePrice(),
                                line.getDiscountAmount(),
                                line.getTaxableValue(),
                                line.getGstRateSnapshot(),
                                line.getCgstAmount(),
                                line.getSgstAmount(),
                                line.getIgstAmount(),
                                line.getLineTotal()))
                        .toList();

        CreditNoteBalanceResponse balance =
                settlementService.getBalance(note.getId());

        return new CreditNoteResponse(
                note.getId(),
                note.getCreditNoteNumber(),
                note.getFinancialYear(),
                note.getSalesReturn().getId(),
                note.getSalesReturn().getReturnNumber(),
                note.getInvoice().getId(),
                note.getInvoice().getInvoiceNumber(),
                note.getCustomer().getId(),
                note.getCustomerNameSnapshot(),
                note.getStatus(),
                note.getIssueDate(),
                note.getIssuedAt(),
                note.getSellerNameSnapshot(),
                note.getSellerGstinSnapshot(),
                note.getSellerAddressSnapshot(),
                note.getSellerStateCodeSnapshot(),
                note.getCustomerNameSnapshot(),
                note.getCustomerGstinSnapshot(),
                note.getCustomerAddressSnapshot(),
                note.getPlaceOfSupplyStateCode(),
                note.getSubtotal(),
                note.getDiscountTotal(),
                note.getTaxableTotal(),
                note.getCgstTotal(),
                note.getSgstTotal(),
                note.getIgstTotal(),
                note.getGrandTotal(),
                note.getReason(),
                balance,
                lineResponses
        );
    }
}