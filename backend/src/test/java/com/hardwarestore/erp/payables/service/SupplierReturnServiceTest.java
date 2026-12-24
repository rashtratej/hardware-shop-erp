package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.payables.dto.CreateSupplierReturnRequest;
import com.hardwarestore.erp.payables.dto.SupplierReturnLineRequest;
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.entity.SupplierBillItem;
import com.hardwarestore.erp.payables.repository.*;
import com.hardwarestore.erp.purchase.entity.GoodsReceipt;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItemWarehouseAllocation;
import com.hardwarestore.erp.purchase.entity.PurchaseOrder;
import com.hardwarestore.erp.purchase.repository.GoodsReceiptItemRepository;
import com.hardwarestore.erp.purchase.repository.GoodsReceiptItemWarehouseAllocationRepository;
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
import com.hardwarestore.erp.payables.entity.SupplierReturn;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupplierReturnServiceTest {

    @Mock
    private SupplierRepository supplierRepository;

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private GoodsReceiptItemRepository receiptItemRepository;

    @Mock
    private GoodsReceiptItemWarehouseAllocationRepository allocationRepository;

    @Mock
    private SupplierBillItemRepository billItemRepository;

    @Mock
    private SupplierReturnRepository returnRepository;

    @Mock
    private SupplierReturnLineRepository returnLineRepository;

    @Mock
    private SupplierReturnNumberService numberService;

    @Mock
    private SupplierBillRepository billRepository;

    @Mock
    private SupplierCreditRepository creditRepository;

    @Mock
    private InventoryService inventoryService;

    @Mock
    private SupplierReturnAccountingService accountingService;

    private SupplierReturnService service;
    private AppUser user;

    private final UUID supplierId = UUID.randomUUID();
    private final UUID otherSupplierId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID receiptItemId = UUID.randomUUID();
    private final UUID warehouseId = UUID.randomUUID();
    private final UUID billItemId = UUID.randomUUID();

    private Supplier supplier;
    private Supplier otherSupplier;
    private GoodsReceiptItem receiptItem;
    private Warehouse warehouse;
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

        supplier = mock(Supplier.class);
        when(supplier.getId()).thenReturn(supplierId);

        otherSupplier = mock(Supplier.class);
        when(otherSupplier.getId()).thenReturn(otherSupplierId);

        user = mock(AppUser.class);
        when(user.isActive()).thenReturn(true);
        when(user.getId()).thenReturn(userId);

        Product product = mock(Product.class);
        when(product.getName()).thenReturn("Test Product");
        when(product.getSku()).thenReturn("TEST-001");

        PurchaseOrder purchaseOrder = mock(PurchaseOrder.class);
        when(purchaseOrder.getSupplier()).thenReturn(supplier);

        GoodsReceipt goodsReceipt = mock(GoodsReceipt.class);
        when(goodsReceipt.getPurchaseOrder()).thenReturn(purchaseOrder);
        when(goodsReceipt.getReceiptDate())
                .thenReturn(LocalDate.of(2026, 12, 1));

        receiptItem = mock(GoodsReceiptItem.class);
        when(receiptItem.getId()).thenReturn(receiptItemId);
        when(receiptItem.getGoodsReceipt()).thenReturn(goodsReceipt);
        when(receiptItem.getProduct()).thenReturn(product);
        when(receiptItem.getReceivedQuantity())
                .thenReturn(new BigDecimal("10.000"));

        warehouse = mock(Warehouse.class);
        when(warehouse.getId()).thenReturn(warehouseId);
        when(warehouse.getCode()).thenReturn("MAIN");
        when(warehouse.isActive()).thenReturn(true);

        allocation = mock(GoodsReceiptItemWarehouseAllocation.class);
        when(allocation.getWarehouse()).thenReturn(warehouse);
        when(allocation.getAllocatedQuantity())
                .thenReturn(new BigDecimal("10.000"));
        when(allocation.getUnitCostSnapshot())
                .thenReturn(new BigDecimal("100.0000"));

        when(supplierRepository.findByIdAndActiveTrue(supplierId))
                .thenReturn(Optional.of(supplier));
        when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));
        when(receiptItemRepository.findByIdForUpdate(receiptItemId))
                .thenReturn(Optional.of(receiptItem));
        when(allocationRepository
                .findByGoodsReceiptItemIdOrderByWarehouseCodeAsc(receiptItemId))
                .thenReturn(List.of(allocation));
        when(returnLineRepository
                .sumApprovedQuantityByReceiptItemIdAndWarehouseId(
                        receiptItemId, warehouseId))
                .thenReturn(BigDecimal.ZERO);
        when(returnLineRepository
                .sumApprovedUnbilledQuantityByReceiptItemId(receiptItemId))
                .thenReturn(BigDecimal.ZERO);
        when(returnLineRepository
                .sumApprovedQuantityBySupplierBillItemId(billItemId))
                .thenReturn(new BigDecimal("2.000"));
    }

    @Test
    void rejectsReturnQuantityAboveWarehouseAllocation() {
        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(
                        request(null, "10.001"),
                        userId.toString()));

        verify(returnRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsUnbilledReturnAboveRemainingUnbilledQuantity() {
        when(billItemRepository.sumNonVoidedBilledQuantity(receiptItemId))
                .thenReturn(new BigDecimal("8.000"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(
                        request(null, "3.000"),
                        userId.toString()));

        verify(returnRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsBilledReturnAboveRemainingBilledQuantity() {
        SupplierBill bill = mock(SupplierBill.class);
        when(bill.getSupplier()).thenReturn(supplier);
        when(bill.getStatus()).thenReturn("ISSUED");

        SupplierBillItem billItem = mock(SupplierBillItem.class);
        when(billItem.getId()).thenReturn(billItemId);
        when(billItem.getGoodsReceiptItem()).thenReturn(receiptItem);
        when(billItem.getSupplierBill()).thenReturn(bill);
        when(billItem.getBilledQuantity())
                .thenReturn(new BigDecimal("5.000"));

        when(billItemRepository.findById(billItemId))
                .thenReturn(Optional.of(billItem));

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(
                        request(billItemId, "4.000"),
                        userId.toString()));

        verify(returnRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsGoodsReceiptBelongingToAnotherSupplier() {
        PurchaseOrder purchaseOrder = mock(PurchaseOrder.class);
        when(purchaseOrder.getSupplier()).thenReturn(otherSupplier);

        GoodsReceipt goodsReceipt = mock(GoodsReceipt.class);
        when(goodsReceipt.getPurchaseOrder()).thenReturn(purchaseOrder);

        when(receiptItem.getGoodsReceipt()).thenReturn(goodsReceipt);

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(
                        request(null, "1.000"),
                        userId.toString()));

        verify(returnRepository, never()).saveAndFlush(any());
    }


    @Test
    void inactiveUserCannotApproveSupplierReturn() {
        UUID returnId = UUID.randomUUID();

        when(user.isActive()).thenReturn(false);

        assertThrows(
                ResourceConflictException.class,
                () -> service.approve(returnId, userId.toString()));

        verifyNoInteractions(returnRepository);
        verifyNoInteractions(inventoryService);
        verifyNoInteractions(accountingService);
    }

    @Test
    void alreadyApprovedSupplierReturnCannotBeApprovedAgain() {
        UUID returnId = UUID.randomUUID();

        SupplierReturn supplierReturn = mock(SupplierReturn.class);
        when(supplierReturn.getStatus()).thenReturn("APPROVED");

        when(returnRepository.findById(returnId))
                .thenReturn(Optional.of(supplierReturn));

        assertThrows(
                ResourceConflictException.class,
                () -> service.approve(returnId, userId.toString()));

        verify(returnRepository, never()).findByIdForUpdate(any());
        verifyNoInteractions(inventoryService);
        verifyNoInteractions(accountingService);
    }

    @Test
    void supplierReturnWithoutLinesCannotBeApproved() {
        UUID returnId = UUID.randomUUID();

        SupplierReturn supplierReturn = mock(SupplierReturn.class);
        when(supplierReturn.getStatus()).thenReturn("DRAFT");

        when(returnRepository.findById(returnId))
                .thenReturn(Optional.of(supplierReturn));

        when(returnLineRepository.findBySupplierReturnId(returnId))
                .thenReturn(List.of());

        assertThrows(
                ResourceConflictException.class,
                () -> service.approve(returnId, userId.toString()));

        verify(returnRepository, never()).findByIdForUpdate(any());
        verifyNoInteractions(inventoryService);
        verifyNoInteractions(accountingService);
    }

    @Test
    void rejectsDuplicateReceiptBillAndWarehouseLines() {
        CreateSupplierReturnRequest request =
                new CreateSupplierReturnRequest(
                        supplierId,
                        LocalDate.of(2026, 12, 10),
                        "Damaged goods",
                        null,
                        List.of(
                                line(null, "1.000"),
                                line(null, "2.000")));

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(
                        request,
                        userId.toString()));

        verify(receiptItemRepository, never()).findByIdForUpdate(any());
        verify(returnRepository, never()).saveAndFlush(any());
    }

    private CreateSupplierReturnRequest request(
            UUID supplierBillItemId,
            String quantity) {

        return new CreateSupplierReturnRequest(
                supplierId,
                LocalDate.of(2026, 12, 10),
                "Damaged goods",
                null,
                List.of(line(supplierBillItemId, quantity)));
    }

    private SupplierReturnLineRequest line(
            UUID supplierBillItemId,
            String quantity) {

        return new SupplierReturnLineRequest(
                receiptItemId,
                supplierBillItemId,
                warehouseId,
                new BigDecimal(quantity));
    }
}
