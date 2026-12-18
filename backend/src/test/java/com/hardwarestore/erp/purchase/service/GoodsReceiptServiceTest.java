package com.hardwarestore.erp.purchase.service;

import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import com.hardwarestore.erp.auth.entity.AppUser;
import static org.mockito.Mockito.lenient;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.entity.UnitOfMeasurement;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.purchase.dto.GoodsReceiptItemRequest;
import com.hardwarestore.erp.purchase.dto.GoodsReceiptRequest;
import com.hardwarestore.erp.purchase.entity.*;
import com.hardwarestore.erp.purchase.repository.*;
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


@MockitoSettings(strictness = Strictness.LENIENT)
@ExtendWith(MockitoExtension.class)
class GoodsReceiptServiceTest {

    @Mock
    private PurchaseOrderRepository purchaseOrderRepository;
    @Mock
    private PurchaseOrderItemRepository purchaseOrderItemRepository;
    @Mock
    private GoodsReceiptRepository goodsReceiptRepository;
    @Mock
    private GoodsReceiptItemRepository goodsReceiptItemRepository;
    @Mock
    private InventoryService inventoryService;
    @Mock
    private AppUserRepository appUserRepository;

    private GoodsReceiptService service;

    private final UUID orderId = UUID.randomUUID();
    private final UUID orderItemId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private PurchaseOrder order;
    private PurchaseOrderItem orderItem;
    private Product product;
    private UnitOfMeasurement uom;

    @BeforeEach
    void setUp() {
        service = new GoodsReceiptService(
                purchaseOrderRepository,
                purchaseOrderItemRepository,
                goodsReceiptRepository,
                goodsReceiptItemRepository,
                inventoryService,
                appUserRepository
        );

        order = mock(PurchaseOrder.class);
        when(order.getId()).thenReturn(orderId);
        when(order.getPoNumber()).thenReturn("PO-TEST");
        when(order.getStatus()).thenReturn(PurchaseOrderStatus.APPROVED);

        product = mock(Product.class);
        when(product.getId()).thenReturn(productId);
        when(product.getSku()).thenReturn("TEST-001");
        when(product.getName()).thenReturn("Test Product");
        when(product.getHsnCode()).thenReturn("123456");
        when(product.getUom()).thenReturn(uom);

        uom = mock(UnitOfMeasurement.class);
        when(uom.getQuantityScale()).thenReturn((short)2);

        // Re-stub after creating the UOM mock.
        when(product.getUom()).thenReturn(uom);

        orderItem = mock(PurchaseOrderItem.class);
        when(orderItem.getId()).thenReturn(orderItemId);
        when(orderItem.getProduct()).thenReturn(product);
        when(orderItem.getUnitCost()).thenReturn(new BigDecimal("100.00"));
        when(orderItem.getSkuSnapshot()).thenReturn("TEST-001");
        when(orderItem.getProductNameSnapshot()).thenReturn("Test Product");
        when(orderItem.getUomCodeSnapshot()).thenReturn("PCS");

        AppUser user = mock(AppUser.class);
        when(user.getId()).thenReturn(userId);
        when(appUserRepository.findById(userId))
                .thenReturn(Optional.of(user));

        lenient().when(purchaseOrderRepository.findByIdForUpdate(orderId))
                .thenReturn(Optional.of(order));
        when(purchaseOrderItemRepository.findByPurchaseOrderId(orderId))
                .thenReturn(List.of(orderItem));

        when(goodsReceiptRepository.saveAndFlush(any(GoodsReceipt.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void partialReceiptMarksOrderPartiallyReceived() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("5.000"));

        service.create(orderId, request("2.000"), userId.toString());

        verify(order).markPartiallyReceived();
        verify(order, never()).markReceived();
        verify(inventoryService).receivePurchaseGoods(
                eq(productId),
                eq(new BigDecimal("2.000")),
                eq(new BigDecimal("100.00")),
                any(),
                anyString(),
                eq(userId.toString())
        );
    }

    @Test
    void finalReceiptMarksOrderReceived() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("2.000"))
                .thenReturn(BigDecimal.ZERO);

        service.create(orderId, request("2.000"), userId.toString());

        verify(order).markReceived();
        verify(order, never()).markPartiallyReceived();
    }

    @Test
    void rejectsQuantityAboveOutstandingBeforeSavingReceipt() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("5.000"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.create(
                        orderId,
                        request("6.000"),
                        userId.toString()
                )
        );

        verify(goodsReceiptRepository, never())
                .saveAndFlush(any(GoodsReceipt.class));
        verify(inventoryService, never())
                .receivePurchaseGoods(
                        any(), any(), any(), any(), any(), anyString()
                );
    }

    @Test
    void rejectsDuplicatePurchaseOrderItem() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("5.000"));

        GoodsReceiptRequest request = new GoodsReceiptRequest(
                LocalDate.now(),
                null,
                null,
                List.of(
                        new GoodsReceiptItemRequest(
                                orderItemId,
                                new BigDecimal("1.000")
                        ),
                        new GoodsReceiptItemRequest(
                                orderItemId,
                                new BigDecimal("1.000")
                        )
                )
        );

        assertThrows(
                ResourceConflictException.class,
                () -> service.create(orderId, request, userId.toString())
        );

        verify(goodsReceiptRepository, never())
                .saveAndFlush(any(GoodsReceipt.class));
    }

    @Test
    void rejectsItemFromAnotherPurchaseOrder() {
        when(purchaseOrderItemRepository.findByPurchaseOrderId(orderId))
                .thenReturn(List.of());

        assertThrows(
                ResourceConflictException.class,
                () -> service.create(
                        orderId,
                        request("1.000"),
                        userId.toString()
                )
        );

        verify(goodsReceiptRepository, never())
                .saveAndFlush(any(GoodsReceipt.class));
        verify(inventoryService, never())
                .receivePurchaseGoods(
                        any(), any(), any(), any(), any(), anyString()
                );
    }

    @Test
    void rejectsQuantityExceedingUomPrecisionBeforeSavingReceipt() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("5.000"));

        assertThrows(
                ResourceConflictException.class,
                () -> service.create(
                        orderId,
                        request("1.001"),
                        userId.toString()
                )
        );

        verify(goodsReceiptRepository, never())
                .saveAndFlush(any(GoodsReceipt.class));
        verify(inventoryService, never())
                .receivePurchaseGoods(
                        any(), any(), any(), any(), any(), anyString()
                );
    }

    private GoodsReceiptRequest request(String quantity) {
        return new GoodsReceiptRequest(
                LocalDate.of(2026, 11, 27),
                "DN-TEST",
                "Test receipt",
                List.of(
                        new GoodsReceiptItemRequest(
                                orderItemId,
                                new BigDecimal(quantity)
                        )
                )
        );
    }
}
