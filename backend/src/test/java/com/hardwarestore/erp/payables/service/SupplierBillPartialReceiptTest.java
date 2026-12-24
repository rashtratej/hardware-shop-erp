package com.hardwarestore.erp.payables.service;

import com.hardwarestore.erp.accounting.repository.ShopSettingsRepository;
import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.payables.dto.CreateSupplierBillRequest;
import com.hardwarestore.erp.payables.dto.SupplierBillLineRequest;
import com.hardwarestore.erp.payables.entity.SupplierBill;
import com.hardwarestore.erp.payables.repository.SupplierBillItemRepository;
import com.hardwarestore.erp.payables.repository.SupplierBillRepository;
import com.hardwarestore.erp.payables.repository.SupplierReturnLineRepository;
import com.hardwarestore.erp.purchase.entity.GoodsReceipt;
import com.hardwarestore.erp.purchase.entity.GoodsReceiptItem;
import com.hardwarestore.erp.purchase.entity.PurchaseOrder;
import com.hardwarestore.erp.purchase.repository.GoodsReceiptItemRepository;
import com.hardwarestore.erp.supplier.entity.Supplier;
import com.hardwarestore.erp.supplier.repository.SupplierRepository;
import com.hardwarestore.erp.catalogue.entity.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupplierBillPartialReceiptTest {

    @Mock
    private SupplierRepository supplierRepository;
    @Mock
    private AppUserRepository userRepository;
    @Mock
    private GoodsReceiptItemRepository receiptItemRepository;
    @Mock
    private SupplierBillRepository billRepository;
    @Mock
    private SupplierBillItemRepository billItemRepository;

    @Mock
    private ShopSettingsRepository shopSettingsRepository;

    @Mock
    private SupplierBillAccountingService supplierBillAccountingService;

    @Mock
    private SupplierReturnLineRepository supplierReturnLineRepository;

    private SupplierBillService service;

    private final UUID supplierId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID receiptItemId = UUID.randomUUID();

    private Supplier supplier;
    private AppUser user;
    private GoodsReceiptItem receiptItem;

    @BeforeEach
    void setUp() {
        service = new SupplierBillService(
                supplierRepository,
                userRepository,
                receiptItemRepository,
                billRepository,
                billItemRepository,
                shopSettingsRepository,
                supplierBillAccountingService,
                supplierReturnLineRepository);

        supplier = mock(Supplier.class);
        when(supplier.getId()).thenReturn(supplierId);
        when(supplier.getName()).thenReturn("Test Supplier");

        user = mock(AppUser.class);

        Product product = mock(Product.class);
        when(product.getName()).thenReturn("Test Product");
        when(product.getSku()).thenReturn("TEST-001");

        PurchaseOrder purchaseOrder = mock(PurchaseOrder.class);
        when(purchaseOrder.getSupplier()).thenReturn(supplier);

        GoodsReceipt goodsReceipt = mock(GoodsReceipt.class);
        when(goodsReceipt.getPurchaseOrder()).thenReturn(purchaseOrder);

        receiptItem = mock(GoodsReceiptItem.class);
        when(receiptItem.getId()).thenReturn(receiptItemId);
        when(receiptItem.getReceivedQuantity())
                .thenReturn(new BigDecimal("10.000"));
        when(receiptItem.getGoodsReceipt()).thenReturn(goodsReceipt);
        when(receiptItem.getProduct()).thenReturn(product);

        when(supplierRepository.findByIdAndActiveTrue(supplierId))
                .thenReturn(Optional.of(supplier));
        when(userRepository.findById(userId))
                .thenReturn(Optional.of(user));
        when(receiptItemRepository.findByIdForUpdate(receiptItemId))
                .thenReturn(Optional.of(receiptItem));
        when(billRepository.existsBySupplierIdAndSupplierInvoiceNumberIgnoreCase(
                eq(supplierId), anyString()))
                .thenReturn(false);
        when(billRepository.saveAndFlush(any(SupplierBill.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void allowsSplitBillingButRejectsQuantityAboveReceipt() {
        when(billItemRepository.sumNonVoidedBilledQuantity(receiptItemId))
                .thenReturn(
                        new BigDecimal("0.000"),
                        new BigDecimal("4.000"),
                        new BigDecimal("10.000"));

        service.createDraft(request("SUP-100", "4.000"),
                userId.toString());

        service.createDraft(request("SUP-101", "6.000"),
                userId.toString());

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(
                        request("SUP-102", "0.001"),
                        userId.toString()));

        verify(billItemRepository, times(2))
                .save(any());
        verify(receiptItemRepository, times(3))
                .findByIdForUpdate(receiptItemId);
    }

    private CreateSupplierBillRequest request(
            String invoiceNumber,
            String quantity) {
        return new CreateSupplierBillRequest(
                supplierId,
                invoiceNumber,
                LocalDate.of(2026, 11, 27),
                LocalDate.of(2026, 12, 27),
                null,
                List.of(new SupplierBillLineRequest(
                        receiptItemId,
                        new BigDecimal(quantity),
                        new BigDecimal("100.00"),
                        new BigDecimal("18.00"))));
    }
}
