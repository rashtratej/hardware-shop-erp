package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.inventory.dto.SupplierReturnAllocation;
import com.hardwarestore.erp.inventory.dto.SupplierReturnCost;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierBillItem;
import com.hardwarestore.erp.payables.entity.SupplierCredit;
import com.hardwarestore.erp.payables.entity.SupplierReturn;
import com.hardwarestore.erp.payables.entity.SupplierReturnLine;
import com.hardwarestore.erp.payables.repository.*;
import com.hardwarestore.erp.purchase.entity.*;
import com.hardwarestore.erp.purchase.repository.*;
import com.hardwarestore.erp.supplier.entity.Supplier;
import com.hardwarestore.erp.supplier.repository.SupplierRepository;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupplierReturnApprovalServiceTest {

    @Mock private SupplierRepository supplierRepository;
    @Mock private AppUserRepository userRepository;
    @Mock private GoodsReceiptItemRepository receiptItemRepository;
    @Mock private GoodsReceiptItemWarehouseAllocationRepository allocationRepository;
    @Mock private SupplierBillItemRepository billItemRepository;
    @Mock private SupplierReturnRepository returnRepository;
    @Mock private SupplierReturnLineRepository returnLineRepository;
    @Mock private SupplierReturnNumberService numberService;
    @Mock private SupplierBillRepository billRepository;
    @Mock private SupplierCreditRepository creditRepository;
    @Mock private InventoryService inventoryService;
    @Mock private SupplierReturnAccountingService accountingService;

    private SupplierReturnService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID returnId = UUID.randomUUID();
    private final UUID receiptId = UUID.randomUUID();
    private final UUID warehouseId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID billId = UUID.randomUUID();

    private AppUser approver;
    private Supplier supplier;
    private Product product;
    private Warehouse warehouse;
    private GoodsReceiptItem receiptItem;
    private GoodsReceiptItemWarehouseAllocation allocation;

    @BeforeEach
    void setUp() {
        service = new SupplierReturnService(
                supplierRepository,
                userRepository,
                receiptItemRepository,
                allocationRepository,
                billItemRepository,
                returnRepository,
                returnLineRepository,
                numberService,
                billRepository,
                creditRepository,
                inventoryService,
                accountingService);

        approver = mock(AppUser.class);
        when(approver.getId()).thenReturn(userId);
        when(approver.isActive()).thenReturn(true);

        supplier = mock(Supplier.class);
        when(supplier.getId()).thenReturn(UUID.randomUUID());
        when(supplier.getName()).thenReturn("Test Supplier");

        product = mock(Product.class);
        when(product.getId()).thenReturn(productId);
        when(product.getName()).thenReturn("Test Product");
        when(product.getSku()).thenReturn("TEST-001");

        warehouse = mock(Warehouse.class);
        when(warehouse.getId()).thenReturn(warehouseId);
        when(warehouse.getCode()).thenReturn("MAIN");
        when(warehouse.isActive()).thenReturn(true);

        PurchaseOrder purchaseOrder = mock(PurchaseOrder.class);
        when(purchaseOrder.getSupplier()).thenReturn(supplier);

        GoodsReceipt goodsReceipt = mock(GoodsReceipt.class);
        when(goodsReceipt.getPurchaseOrder()).thenReturn(purchaseOrder);
        when(goodsReceipt.getReceiptDate())
                .thenReturn(LocalDate.now().minusDays(10));

        receiptItem = mock(GoodsReceiptItem.class);
        when(receiptItem.getId()).thenReturn(receiptId);
        when(receiptItem.getGoodsReceipt()).thenReturn(goodsReceipt);
        when(receiptItem.getProduct()).thenReturn(product);
        when(receiptItem.getReceivedQuantity())
                .thenReturn(new BigDecimal("10.000"));

        allocation = mock(GoodsReceiptItemWarehouseAllocation.class);
        when(allocation.getWarehouse()).thenReturn(warehouse);
        when(allocation.getAllocatedQuantity())
                .thenReturn(new BigDecimal("10.000"));
        when(allocation.getUnitCostSnapshot())
                .thenReturn(new BigDecimal("100.0000"));

        when(userRepository.findById(userId))
                .thenReturn(Optional.of(approver));

        when(receiptItemRepository.findByIdForUpdate(receiptId))
                .thenReturn(Optional.of(receiptItem));

        when(allocationRepository
                .findByGoodsReceiptItemIdOrderByWarehouseCodeAsc(receiptId))
                .thenReturn(List.of(allocation));

        when(returnLineRepository
                .sumApprovedQuantityByReceiptItemIdAndWarehouseId(
                        receiptId, warehouseId))
                .thenReturn(BigDecimal.ZERO);

        when(returnLineRepository.sumApprovedQuantityByReceiptItemId(receiptId))
                .thenReturn(BigDecimal.ZERO);

        when(returnLineRepository.sumApprovedUnbilledQuantityByReceiptItemId(receiptId))
                .thenReturn(BigDecimal.ZERO);

        when(returnLineRepository.sumApprovedQuantityBySupplierBillItemId(any()))
                .thenReturn(BigDecimal.ZERO);

        when(billItemRepository.sumNonVoidedBilledQuantity(receiptId))
                .thenReturn(BigDecimal.ZERO);

        when(inventoryService.dispatchSupplierReturnAllocations(
                anyList(), eq(returnId), any(), eq(userId.toString())))
                .thenReturn(List.of(
                        new SupplierReturnCost(
                                productId,
                                warehouseId,
                                new BigDecimal("10.000"),
                                new BigDecimal("95.0000"),
                                new BigDecimal("950.0000"))));
    }

    @Test
    void approvesUnbilledReturnAndReversesGrni() {
        SupplierReturn supplierReturn = createReturn(null);

        when(returnRepository.findById(returnId))
                .thenReturn(Optional.of(supplierReturn));

        when(returnRepository.findByIdForUpdate(returnId))
                .thenReturn(Optional.of(supplierReturn));

        SupplierReturnLine line = createLine(supplierReturn, null);

        when(returnLineRepository.findBySupplierReturnId(returnId))
                .thenReturn(List.of(line));

        SupplierReturnResponseHolder result = approve(supplierReturn);

        assertEquals("APPROVED", supplierReturn.getStatus());
        assertEquals(0, supplierReturn.getCreditTotal()
                .compareTo(new BigDecimal("0.00")));
        assertEquals(0, supplierReturn.getGrniReversalTotal()
                .compareTo(new BigDecimal("1000.00")));
        assertEquals(0, supplierReturn.getInventoryValueTotal()
                .compareTo(new BigDecimal("950.00")));

        assertEquals(0, line.getGrniReversalAmount()
                .compareTo(new BigDecimal("1000.00")));
        assertEquals(0, line.getInventoryValue()
                .compareTo(new BigDecimal("950.00")));

        verify(creditRepository, never()).saveAndFlush(any());
        verify(accountingService).postSupplierReturn(
                eq(supplierReturn), anyList(), eq(userId));
    }

    @Test
    void approvesBilledIntraStateReturnWithCgstAndSgst() {
        SupplierBill bill = createBill(SupplierBill.GstTreatment.INTRA_STATE);

        SupplierReturn supplierReturn = createReturn(bill);

        when(returnRepository.findById(returnId))
                .thenReturn(Optional.of(supplierReturn));

        when(returnRepository.findByIdForUpdate(returnId))
                .thenReturn(Optional.of(supplierReturn));

        SupplierBillItem billItem = createBillItem(bill);

        when(billItemRepository.sumNonVoidedBilledQuantity(receiptId))
                .thenReturn(new BigDecimal("10.000"));

        SupplierReturnLine line = createLine(supplierReturn, billItem);

        when(returnLineRepository.findBySupplierReturnId(returnId))
                .thenReturn(List.of(line));

        when(numberService.nextSupplierCredit(any()))
                .thenReturn(new SupplierReturnNumberService.NumberedDocument(
                        "2026-27", "SCN/2026-27/000001"));

        approve(supplierReturn);

        assertEquals("APPROVED", supplierReturn.getStatus());
        assertEquals(0, line.getTaxableCreditAmount()
                .compareTo(new BigDecimal("1000.00")));
        assertEquals(0, line.getCgstCreditAmount()
                .compareTo(new BigDecimal("90.00")));
        assertEquals(0, line.getSgstCreditAmount()
                .compareTo(new BigDecimal("90.00")));
        assertEquals(0, line.getIgstCreditAmount()
                .compareTo(new BigDecimal("0.00")));
        assertEquals(0, line.getSupplierCreditAmount()
                .compareTo(new BigDecimal("1180.00")));

        assertEquals(0, supplierReturn.getCreditTotal()
                .compareTo(new BigDecimal("1180.00")));

        verify(creditRepository).saveAndFlush(any(SupplierCredit.class));
        verify(accountingService).postSupplierReturn(
                eq(supplierReturn), anyList(), eq(userId));
    }

    @Test
    void approvesBilledInterStateReturnWithIgst() {
        SupplierBill bill = createBill(SupplierBill.GstTreatment.INTER_STATE);

        SupplierReturn supplierReturn = createReturn(bill);

        when(returnRepository.findById(returnId))
                .thenReturn(Optional.of(supplierReturn));

        when(returnRepository.findByIdForUpdate(returnId))
                .thenReturn(Optional.of(supplierReturn));

        SupplierBillItem billItem = createBillItem(bill);

        when(billItemRepository.sumNonVoidedBilledQuantity(receiptId))
                .thenReturn(new BigDecimal("10.000"));

        SupplierReturnLine line = createLine(supplierReturn, billItem);

        when(returnLineRepository.findBySupplierReturnId(returnId))
                .thenReturn(List.of(line));

        when(numberService.nextSupplierCredit(any()))
                .thenReturn(new SupplierReturnNumberService.NumberedDocument(
                        "2026-27", "SCN/2026-27/000002"));

        approve(supplierReturn);

        assertEquals(0, line.getCgstCreditAmount()
                .compareTo(new BigDecimal("0.00")));
        assertEquals(0, line.getSgstCreditAmount()
                .compareTo(new BigDecimal("0.00")));
        assertEquals(0, line.getIgstCreditAmount()
                .compareTo(new BigDecimal("180.00")));
        assertEquals(0, line.getSupplierCreditAmount()
                .compareTo(new BigDecimal("1180.00")));

        verify(creditRepository).saveAndFlush(any(SupplierCredit.class));
    }

    private SupplierReturn createReturn(SupplierBill bill) {
        return SupplierReturn.create(
                "SPR/2026-27/000001",
                "2026-27",
                supplier,
                LocalDate.now().minusDays(1),
                "Damaged goods",
                "Approval test",
                approver);
    }

    private SupplierBill createBill(SupplierBill.GstTreatment treatment) {
        SupplierBill bill = mock(SupplierBill.class);

        when(bill.getId()).thenReturn(billId);
        when(bill.getSupplier()).thenReturn(supplier);
        when(bill.getStatus()).thenReturn("ISSUED");
        when(bill.getBillDate()).thenReturn(LocalDate.now().minusDays(5));
        when(bill.getGstTreatment()).thenReturn(treatment);

        when(billRepository.findByIdForUpdate(billId))
                .thenReturn(Optional.of(bill));

        return bill;
    }

    private SupplierBillItem createBillItem(SupplierBill bill) {
        return SupplierBillItem.create(
                bill,
                receiptItem,
                new BigDecimal("10.000"),
                new BigDecimal("100.00"),
                new BigDecimal("18.00"),
                new BigDecimal("1000.00"),
                new BigDecimal("180.00"),
                new BigDecimal("1180.00"));
    }

    private SupplierReturnLine createLine(
            SupplierReturn supplierReturn,
            SupplierBillItem billItem) {

        return SupplierReturnLine.create(
                supplierReturn,
                receiptItem,
                billItem,
                warehouse,
                new BigDecimal("10.000"),
                new BigDecimal("100.0000"));
    }

    private SupplierReturnResponseHolder approve(
            SupplierReturn supplierReturn) {

        return new SupplierReturnResponseHolder(
                service.approve(returnId, userId.toString()));
    }

    private record SupplierReturnResponseHolder(
            com.hardwarestore.erp.payables.dto.SupplierReturnResponse response) {}
}
