package com.hardwarestore.erp.sales.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.GstRate;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.entity.UnitOfMeasurement;
import com.hardwarestore.erp.catalogue.repository.ProductRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.customer.entity.Customer;
import com.hardwarestore.erp.customer.repository.CustomerRepository;
import com.hardwarestore.erp.inventory.dto.SalesDispatchAllocation;
import com.hardwarestore.erp.inventory.dto.SalesDispatchCost;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.sales.entity.SalesOrder;
import com.hardwarestore.erp.sales.entity.SalesOrderItem;
import com.hardwarestore.erp.sales.entity.SalesOrderItemDispatchAllocation;
import com.hardwarestore.erp.sales.entity.SalesOrderStatus;
import com.hardwarestore.erp.sales.repository.SalesOrderItemDispatchAllocationRepository;
import com.hardwarestore.erp.sales.repository.SalesOrderItemRepository;
import com.hardwarestore.erp.sales.repository.SalesOrderRepository;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SalesOrderServiceTest {

    @Mock private SalesOrderRepository orderRepository;
    @Mock private SalesOrderItemRepository itemRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private ProductRepository productRepository;
    @Mock private AppUserRepository appUserRepository;
    @Mock private InventoryService inventoryService;
    @Mock private WarehouseRepository warehouseRepository;
    @Mock private SalesOrderItemDispatchAllocationRepository allocationRepository;

    private SalesOrderService service;

    private UUID userId;
    private UUID orderId;
    private UUID itemId;
    private UUID productId;
    private UUID mainId;
    private UUID secondaryId;

    private SalesOrder order;
    private SalesOrderItem item;
    private SalesOrderItemDispatchAllocation mainAllocation;
    private SalesOrderItemDispatchAllocation secondaryAllocation;

    @BeforeEach
    void setUp() {
        service = new SalesOrderService(
                orderRepository,
                itemRepository,
                customerRepository,
                productRepository,
                appUserRepository,
                inventoryService,
                warehouseRepository,
                allocationRepository
        );

        userId = UUID.randomUUID();
        orderId = UUID.randomUUID();
        itemId = UUID.randomUUID();
        productId = UUID.randomUUID();
        mainId = UUID.randomUUID();
        secondaryId = UUID.randomUUID();

        Customer customer = mock(Customer.class);
        lenient().when(customer.getId()).thenReturn(UUID.randomUUID());
        lenient().when(customer.getName()).thenReturn("Test Customer");

        order = SalesOrder.create(
                "SO-TEST-001",
                customer,
                LocalDate.of(2026, 12, 20),
                "Test order",
                userId
        );
        ReflectionTestUtils.setField(order, "id", orderId);

        UnitOfMeasurement uom = mock(UnitOfMeasurement.class);
        lenient().when(uom.getCode()).thenReturn("PCS");
        lenient().when(uom.getQuantityScale()).thenReturn((short) 3);

        GstRate gst = mock(GstRate.class);
        lenient().when(gst.getGstRate()).thenReturn(new BigDecimal("18.00"));

        Product product = mock(Product.class);
        lenient().when(product.getId()).thenReturn(productId);
        lenient().when(product.getSku()).thenReturn("TEST-001");
        lenient().when(product.getName()).thenReturn("Test Product");
        lenient().when(product.getHsnCode()).thenReturn("123456");
        lenient().when(product.getUom()).thenReturn(uom);
        lenient().when(product.getGstRate()).thenReturn(gst);

        item = SalesOrderItem.create(
                order,
                product,
                1,
                new BigDecimal("5.000"),
                new BigDecimal("200.00"),
                new BigDecimal("18.00"),
                new BigDecimal("1000.00"),
                new BigDecimal("180.00"),
                new BigDecimal("1180.00")
        );
        ReflectionTestUtils.setField(item, "id", itemId);

        Warehouse main = Warehouse.create("MAIN", "Main Warehouse", null, userId);
        Warehouse secondary = Warehouse.create(
                "WH-02", "Secondary Warehouse", null, userId
        );
        ReflectionTestUtils.setField(main, "id", mainId);
        ReflectionTestUtils.setField(secondary, "id", secondaryId);

        mainAllocation = SalesOrderItemDispatchAllocation.create(
                item, main, new BigDecimal("2.000")
        );
        secondaryAllocation = SalesOrderItemDispatchAllocation.create(
                item, secondary, new BigDecimal("3.000")
        );

        lenient().when(appUserRepository.findById(userId))
                .thenReturn(Optional.of(
                        AppUser.createAdmin("admin@test.local", "Admin", "hash")
                ));

        lenient().when(orderRepository.findByIdForUpdate(orderId))
                .thenReturn(Optional.of(order));

        lenient().when(itemRepository.findBySalesOrderIdOrderByLineNumber(orderId))
                .thenReturn(List.of(item));

        lenient().when(allocationRepository
                .findBySalesOrderItemIdInOrderBySalesOrderItemIdAscWarehouseCodeAsc(
                        anyList()
                ))
                .thenAnswer(invocation -> List.of(mainAllocation, secondaryAllocation));

        lenient().when(allocationRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void confirmsOrderAndCapturesWarehouseSpecificCostSnapshots() {
        when(inventoryService.dispatchSalesOrderAllocations(
                anyList(), eq(orderId), anyString(), eq(userId.toString())
        )).thenReturn(List.of(
                new SalesDispatchCost(
                        productId,
                        mainId,
                        new BigDecimal("2.000"),
                        new BigDecimal("100.0000"),
                        new BigDecimal("200.0000")
                ),
                new SalesDispatchCost(
                        productId,
                        secondaryId,
                        new BigDecimal("3.000"),
                        new BigDecimal("120.0000"),
                        new BigDecimal("360.0000")
                )
        ));

        var response = service.confirm(orderId, userId.toString());

        assertEquals(SalesOrderStatus.CONFIRMED, order.getStatus());
        assertNotNull(order.getConfirmedAt());

        assertEquals(
                new BigDecimal("100.0000"),
                mainAllocation.getUnitCostSnapshot()
        );
        assertEquals(
                new BigDecimal("200.0000"),
                mainAllocation.getLineCostSnapshot()
        );

        assertEquals(
                new BigDecimal("120.0000"),
                secondaryAllocation.getUnitCostSnapshot()
        );
        assertEquals(
                new BigDecimal("360.0000"),
                secondaryAllocation.getLineCostSnapshot()
        );

        // Total cost = 200 + 360 = 560; aggregate unit cost = 560 / 5.
        assertEquals(
                new BigDecimal("112.0000"),
                item.getUnitCostSnapshot()
        );

        assertEquals(SalesOrderStatus.CONFIRMED, response.status());

        ArgumentCaptor<List<SalesDispatchAllocation>> captor =
                ArgumentCaptor.forClass(List.class);

        verify(inventoryService).dispatchSalesOrderAllocations(
                captor.capture(),
                eq(orderId),
                anyString(),
                eq(userId.toString())
        );

        assertEquals(2, captor.getValue().size());
        assertEquals(mainId, captor.getValue().get(0).warehouseId());
        assertEquals(secondaryId, captor.getValue().get(1).warehouseId());

        verify(allocationRepository).saveAllAndFlush(
                List.of(mainAllocation, secondaryAllocation)
        );
        verify(orderRepository).flush();
        verify(itemRepository).flush();
    }

    @Test
    void rejectsConfirmationWhenOrderHasNoWarehouseAllocations() {
        when(allocationRepository
                .findBySalesOrderItemIdInOrderBySalesOrderItemIdAscWarehouseCodeAsc(
                        anyList()
                ))
                .thenReturn(List.of());

        assertThrows(
                ResourceConflictException.class,
                () -> service.confirm(orderId, userId.toString())
        );

        assertEquals(SalesOrderStatus.DRAFT, order.getStatus());
        verify(inventoryService, never()).dispatchSalesOrderAllocations(
                anyList(), any(), anyString(), anyString()
        );
    }

    @Test
    void rejectsConfirmationWhenDispatchCostIsMissing() {
        when(inventoryService.dispatchSalesOrderAllocations(
                anyList(), eq(orderId), anyString(), eq(userId.toString())
        )).thenReturn(List.of(
                new SalesDispatchCost(
                        productId,
                        mainId,
                        new BigDecimal("2.000"),
                        new BigDecimal("100.0000"),
                        new BigDecimal("200.0000")
                )
        ));

        assertThrows(
                IllegalStateException.class,
                () -> service.confirm(orderId, userId.toString())
        );

        assertEquals(SalesOrderStatus.DRAFT, order.getStatus());
        verify(orderRepository, never()).flush();
    }
}
