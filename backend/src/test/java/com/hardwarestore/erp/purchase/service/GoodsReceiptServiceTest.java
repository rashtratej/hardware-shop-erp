package com.hardwarestore.erp.purchase.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.purchase.service.GoodsReceiptAccountingService;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.entity.UnitOfMeasurement;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.inventory.dto.PurchaseGoodsAllocation;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.purchase.dto.*;
import com.hardwarestore.erp.purchase.entity.*;
import com.hardwarestore.erp.purchase.repository.*;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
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
    private GoodsReceiptAccountingService goodsReceiptAccountingService;
    @Mock
    private GoodsReceiptItemWarehouseAllocationRepository allocationRepository;
    @Mock
    private WarehouseRepository warehouseRepository;
    @Mock
    private InventoryService inventoryService;
    @Mock
    private AppUserRepository appUserRepository;

    private GoodsReceiptService service;

    private final UUID orderId = UUID.randomUUID();
    private final UUID orderItemId = UUID.randomUUID();
    private final UUID productId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID mainWarehouseId = UUID.randomUUID();
    private final UUID secondWarehouseId = UUID.randomUUID();

    private PurchaseOrder order;
    private PurchaseOrderItem orderItem;
    private Product product;
    private UnitOfMeasurement uom;
    private Warehouse mainWarehouse;
    private Warehouse secondWarehouse;

    @BeforeEach
    void setUp() {
        service = new GoodsReceiptService(
                purchaseOrderRepository,
                purchaseOrderItemRepository,
                goodsReceiptRepository,
                goodsReceiptItemRepository,
                allocationRepository,
                warehouseRepository,
                inventoryService,
                appUserRepository,
                goodsReceiptAccountingService
        );

        order = mock(PurchaseOrder.class);
        when(order.getId()).thenReturn(orderId);
        when(order.getPoNumber()).thenReturn("PO-TEST");
        when(order.getStatus()).thenReturn(PurchaseOrderStatus.APPROVED);

        uom = mock(UnitOfMeasurement.class);
        when(uom.getQuantityScale()).thenReturn((short) 2);
        when(uom.getCode()).thenReturn("PCS");

        product = mock(Product.class);
        when(product.getId()).thenReturn(productId);
        when(product.getSku()).thenReturn("TEST-001");
        when(product.getName()).thenReturn("Test Product");
        when(product.getHsnCode()).thenReturn("123456");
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

        mainWarehouse = mock(Warehouse.class);
        when(mainWarehouse.getId()).thenReturn(mainWarehouseId);
        when(mainWarehouse.getCode()).thenReturn("MAIN");
        when(mainWarehouse.getName()).thenReturn("Main Warehouse");

        secondWarehouse = mock(Warehouse.class);
        when(secondWarehouse.getId()).thenReturn(secondWarehouseId);
        when(secondWarehouse.getCode()).thenReturn("SECOND");
        when(secondWarehouse.getName()).thenReturn("Second Warehouse");

        lenient().when(purchaseOrderRepository.findByIdForUpdate(orderId))
                .thenReturn(Optional.of(order));
        when(purchaseOrderItemRepository.findByPurchaseOrderId(orderId))
                .thenReturn(List.of(orderItem));

        when(warehouseRepository.findByCodeAndActiveTrue("MAIN"))
                .thenReturn(Optional.of(mainWarehouse));
        when(warehouseRepository.findById(mainWarehouseId))
                .thenReturn(Optional.of(mainWarehouse));
        when(warehouseRepository.findById(secondWarehouseId))
                .thenReturn(Optional.of(secondWarehouse));

        when(goodsReceiptRepository.saveAndFlush(any(GoodsReceipt.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(goodsReceiptItemRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(allocationRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void partialReceiptDefaultsToMainWarehouse() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("5.000"));

        service.create(orderId, request("2.00"), userId.toString());

        verify(order).markPartiallyReceived();
        verify(order, never()).markReceived();

        verify(inventoryService).receivePurchaseGoodsAllocations(
                argThat(allocations ->
                        allocations.size() == 1
                                && allocations.get(0).productId().equals(productId)
                                && allocations.get(0).warehouseId()
                                .equals(mainWarehouseId)
                                && allocations.get(0).quantity()
                                .compareTo(new BigDecimal("2.00")) == 0
                                && allocations.get(0).unitCost()
                                .compareTo(new BigDecimal("100.00")) == 0
                ),
                nullable(UUID.class),
                anyString(),
                eq(userId.toString())
        );
    }

    @Test
    void supportsSplitAllocationAcrossWarehouses() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("5.000"));

        GoodsReceiptRequest request = requestWithAllocations(
                "3.00",
                List.of(
                        new GoodsReceiptWarehouseAllocationRequest(
                                mainWarehouseId,
                                new BigDecimal("1.00")
                        ),
                        new GoodsReceiptWarehouseAllocationRequest(
                                secondWarehouseId,
                                new BigDecimal("2.00")
                        )
                )
        );

        service.create(orderId, request, userId.toString());

        verify(allocationRepository).saveAllAndFlush(argThat(allocations -> {
            int count = 0;
            for (Object ignored : allocations) {
                count++;
            }
            return count == 2;
        }));

        verify(inventoryService).receivePurchaseGoodsAllocations(
                argThat(allocations -> {
                    if (allocations.size() != 2) {
                        return false;
                    }

                    BigDecimal total = allocations.stream()
                            .map(PurchaseGoodsAllocation::quantity)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    return total.compareTo(new BigDecimal("3.00")) == 0
                            && allocations.stream().allMatch(
                            allocation -> allocation.productId().equals(productId)
                                    && allocation.unitCost()
                                    .compareTo(new BigDecimal("100.00")) == 0
                    );
                }),
                nullable(UUID.class),
                anyString(),
                eq(userId.toString())
        );
    }

    @Test
    void finalReceiptMarksOrderReceived() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("2.000"))
                .thenReturn(BigDecimal.ZERO);

        service.create(orderId, request("2.00"), userId.toString());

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
                        request("6.00"),
                        userId.toString()
                )
        );

        verify(goodsReceiptRepository, never())
                .saveAndFlush(any(GoodsReceipt.class));
        verify(inventoryService, never())
                .receivePurchaseGoodsAllocations(
                        anyList(), any(), anyString(), anyString()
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
                                new BigDecimal("1.00"),
                                null
                        ),
                        new GoodsReceiptItemRequest(
                                orderItemId,
                                new BigDecimal("1.00"),
                                null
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
    void rejectsAllocationTotalDifferentFromReceivedQuantity() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("5.000"));

        GoodsReceiptRequest request = requestWithAllocations(
                "3.00",
                List.of(
                        new GoodsReceiptWarehouseAllocationRequest(
                                mainWarehouseId,
                                new BigDecimal("1.00")
                        ),
                        new GoodsReceiptWarehouseAllocationRequest(
                                secondWarehouseId,
                                new BigDecimal("1.00")
                        )
                )
        );

        assertThrows(
                ResourceConflictException.class,
                () -> service.create(orderId, request, userId.toString())
        );

        verify(goodsReceiptRepository, never())
                .saveAndFlush(any(GoodsReceipt.class));
        verify(inventoryService, never())
                .receivePurchaseGoodsAllocations(
                        anyList(), any(), anyString(), anyString()
                );
    }

    @Test
    void rejectsDuplicateWarehouseAllocation() {
        when(orderItem.getOutstandingQuantity())
                .thenReturn(new BigDecimal("5.000"));

        GoodsReceiptRequest request = requestWithAllocations(
                "3.00",
                List.of(
                        new GoodsReceiptWarehouseAllocationRequest(
                                mainWarehouseId,
                                new BigDecimal("1.00")
                        ),
                        new GoodsReceiptWarehouseAllocationRequest(
                                mainWarehouseId,
                                new BigDecimal("2.00")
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
                        request("1.00"),
                        userId.toString()
                )
        );

        verify(goodsReceiptRepository, never())
                .saveAndFlush(any(GoodsReceipt.class));
        verify(inventoryService, never())
                .receivePurchaseGoodsAllocations(
                        anyList(), any(), anyString(), anyString()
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
                .receivePurchaseGoodsAllocations(
                        anyList(), any(), anyString(), anyString()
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
                                new BigDecimal(quantity),
                                null
                        )
                )
        );
    }

    private GoodsReceiptRequest requestWithAllocations(
            String quantity,
            List<GoodsReceiptWarehouseAllocationRequest> allocations
    ) {
        return new GoodsReceiptRequest(
                LocalDate.of(2026, 11, 27),
                "DN-TEST",
                "Test receipt",
                List.of(
                        new GoodsReceiptItemRequest(
                                orderItemId,
                                new BigDecimal(quantity),
                                allocations
                        )
                )
        );
    }
}
