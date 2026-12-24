
package com.hardwarestore.erp.inventory.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.catalogue.repository.ProductRepository;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.entity.UnitOfMeasurement;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.inventory.dto.SupplierReturnAllocation;
import com.hardwarestore.erp.inventory.dto.SupplierReturnCost;
import com.hardwarestore.erp.inventory.entity.InventoryBalance;
import com.hardwarestore.erp.inventory.entity.StockMovement;
import com.hardwarestore.erp.inventory.repository.InventoryBalanceRepository;
import com.hardwarestore.erp.inventory.repository.InventoryProductRepository;
import com.hardwarestore.erp.inventory.repository.OpeningCostInitializationRepository;
import com.hardwarestore.erp.inventory.repository.StockMovementRepository;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.entity.WarehouseStock;
import com.hardwarestore.erp.warehouse.entity.WarehouseStockId;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import com.hardwarestore.erp.warehouse.repository.WarehouseStockRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceSupplierReturnTest {

    @Mock private ProductRepository productRepository;
    @Mock private InventoryBalanceRepository balanceRepository;
    @Mock private StockMovementRepository movementRepository;
    @Mock private AppUserRepository appUserRepository;
    @Mock private WarehouseRepository warehouseRepository;
    @Mock private WarehouseStockRepository warehouseStockRepository;
    @Mock private InventoryProductRepository inventoryProductRepository;
    @Mock private OpeningCostInitializationRepository openingCostRepository;

    private InventoryService service;

    private UUID userId;
    private UUID returnId;
    private UUID productId;
    private UUID mainId;
    private UUID secondaryId;

    private Warehouse main;
    private Warehouse secondary;
    private Product product;
    private InventoryBalance balance;
    private WarehouseStock mainStock;
    private WarehouseStock secondaryStock;

    @BeforeEach
    void setUp() {
        service = new InventoryService(
                productRepository,
                balanceRepository,
                movementRepository,
                appUserRepository,
                warehouseRepository,
                warehouseStockRepository,
                inventoryProductRepository,
                openingCostRepository
        );

        userId = UUID.randomUUID();
        returnId = UUID.randomUUID();
        productId = UUID.randomUUID();
        mainId = UUID.randomUUID();
        secondaryId = UUID.randomUUID();

        main = Warehouse.create("MAIN", "Main Warehouse", null, userId);
        secondary = Warehouse.create("WH-02", "Secondary Warehouse", null, userId);

        ReflectionTestUtils.setField(main, "id", mainId);
        ReflectionTestUtils.setField(secondary, "id", secondaryId);

        UnitOfMeasurement uom = mock(UnitOfMeasurement.class);
        lenient().when(uom.getQuantityScale()).thenReturn((short) 3);

        product = mock(Product.class);
        lenient().when(product.getId()).thenReturn(productId);
        lenient().when(product.getSku()).thenReturn("TEST-001");
        lenient().when(product.getUom()).thenReturn(uom);

        balance = InventoryBalance.create(product);
        balance.applyChange(new BigDecimal("20.000"));

        mainStock = WarehouseStock.create(main, product);
        mainStock.receive(
                new BigDecimal("10.000"),
                new BigDecimal("100.0000")
        );

        secondaryStock = WarehouseStock.create(secondary, product);
        secondaryStock.receive(
                new BigDecimal("10.000"),
                new BigDecimal("120.0000")
        );

        lenient().when(appUserRepository.findById(userId))
                .thenReturn(Optional.of(
                        AppUser.createAdmin("admin@test.local", "Admin", "hash")
                ));

        lenient().when(warehouseRepository.findByIdForUpdate(mainId))
                .thenReturn(Optional.of(main));
        lenient().when(warehouseRepository.findByIdForUpdate(secondaryId))
                .thenReturn(Optional.of(secondary));

        lenient().when(productRepository.findActiveByIdForUpdate(productId))
                .thenReturn(Optional.of(product));

        lenient().when(balanceRepository.findByProductIdForUpdate(productId))
                .thenReturn(Optional.of(balance));

        lenient().when(warehouseStockRepository.findByIdForUpdate(
                any(WarehouseStockId.class)
        )).thenAnswer(invocation -> {
            WarehouseStockId id = invocation.getArgument(0);

            if (mainId.equals(id.getWarehouseId())) {
                return Optional.of(mainStock);
            }

            if (secondaryId.equals(id.getWarehouseId())) {
                return Optional.of(secondaryStock);
            }

            return Optional.empty();
        });

        lenient().when(movementRepository.save(any(StockMovement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private List<SupplierReturnAllocation> splitAllocations(
            String mainQuantity,
            String secondaryQuantity
    ) {
        return List.of(
                new SupplierReturnAllocation(
                        productId, mainId, new BigDecimal(mainQuantity)
                ),
                new SupplierReturnAllocation(
                        productId, secondaryId, new BigDecimal(secondaryQuantity)
                )
        );
    }

    @Test
    void dispatchesReturnUsingEachWarehouseWeightedAverageCost() {
        List<SupplierReturnCost> costs =
                service.dispatchSupplierReturnAllocations(
                        splitAllocations("2.000", "3.000"),
                        returnId,
                        "Defective goods returned",
                        userId.toString()
                );

        assertEquals(2, costs.size());

        assertEquals(new BigDecimal("2.000"), costs.get(0).quantity());
        assertEquals(new BigDecimal("100.0000"), costs.get(0).unitCost());
        assertEquals(new BigDecimal("200.0000"), costs.get(0).lineCost());

        assertEquals(new BigDecimal("3.000"), costs.get(1).quantity());
        assertEquals(new BigDecimal("120.0000"), costs.get(1).unitCost());
        assertEquals(new BigDecimal("360.0000"), costs.get(1).lineCost());

        assertEquals(new BigDecimal("8.000"), mainStock.getQuantityOnHand());
        assertEquals(new BigDecimal("7.000"), secondaryStock.getQuantityOnHand());
        assertEquals(new BigDecimal("15.000"), balance.getQuantityOnHand());

        ArgumentCaptor<StockMovement> captor =
                ArgumentCaptor.forClass(StockMovement.class);

        verify(movementRepository, times(2)).save(captor.capture());

        for (StockMovement movement : captor.getAllValues()) {
            assertEquals("OUT", movement.getMovementType());
            assertEquals("SUPPLIER_RETURN", movement.getReferenceType());
            assertEquals(returnId, movement.getReferenceId());
            assertTrue(movement.getQuantityChange().signum() < 0);
        }

        verify(balanceRepository).flush();
        verify(warehouseStockRepository).flush();
        verify(movementRepository).flush();
    }

    @Test
    void rejectsInactiveWarehouseBeforeChangingStock() {
        secondary.changeActiveStatus(false);

        assertThrows(
                ResourceConflictException.class,
                () -> service.dispatchSupplierReturnAllocations(
                        splitAllocations("2.000", "3.000"),
                        returnId,
                        "Test return",
                        userId.toString()
                )
        );

        assertEquals(new BigDecimal("10.000"), mainStock.getQuantityOnHand());
        assertEquals(new BigDecimal("10.000"), secondaryStock.getQuantityOnHand());
        assertEquals(new BigDecimal("20.000"), balance.getQuantityOnHand());

        verify(movementRepository, never()).save(any(StockMovement.class));
    }

    @Test
    void rejectsDuplicateProductAndWarehouseAllocation() {
        List<SupplierReturnAllocation> duplicate = List.of(
                new SupplierReturnAllocation(
                        productId, mainId, new BigDecimal("1.000")
                ),
                new SupplierReturnAllocation(
                        productId, mainId, new BigDecimal("2.000")
                )
        );

        assertThrows(
                ResourceConflictException.class,
                () -> service.dispatchSupplierReturnAllocations(
                        duplicate,
                        returnId,
                        "Test return",
                        userId.toString()
                )
        );

        assertEquals(new BigDecimal("10.000"), mainStock.getQuantityOnHand());
        verify(movementRepository, never()).save(any(StockMovement.class));
    }

    @Test
    void rejectsReturnThatWouldConsumeMainReservations() {
        InventoryBalance reservedBalance = mock(InventoryBalance.class);

        when(reservedBalance.getQuantityReserved())
                .thenReturn(new BigDecimal("9.000"));

        when(balanceRepository.findByProductIdForUpdate(productId))
                .thenReturn(Optional.of(reservedBalance));

        assertThrows(
                ResourceConflictException.class,
                () -> service.dispatchSupplierReturnAllocations(
                        List.of(new SupplierReturnAllocation(
                                productId, mainId, new BigDecimal("2.000")
                        )),
                        returnId,
                        "Test return",
                        userId.toString()
                )
        );

        assertEquals(new BigDecimal("10.000"), mainStock.getQuantityOnHand());

        verify(movementRepository, never()).save(any(StockMovement.class));
    }

    @Test
    void rejectsReturnWhenWarehouseStockIsInsufficient() {
        assertThrows(
                ResourceConflictException.class,
                () -> service.dispatchSupplierReturnAllocations(
                        List.of(new SupplierReturnAllocation(
                                productId, mainId, new BigDecimal("11.000")
                        )),
                        returnId,
                        "Test return",
                        userId.toString()
                )
        );

        assertEquals(new BigDecimal("10.000"), mainStock.getQuantityOnHand());
        assertEquals(new BigDecimal("20.000"), balance.getQuantityOnHand());

        verify(movementRepository, never()).save(any(StockMovement.class));
    }

    @Test
    void rejectsReturnWhenWarehouseStockIsMissing() {
        when(warehouseStockRepository.findByIdForUpdate(
                any(WarehouseStockId.class)
        )).thenReturn(Optional.empty());

        assertThrows(
                ResourceConflictException.class,
                () -> service.dispatchSupplierReturnAllocations(
                        List.of(new SupplierReturnAllocation(
                                productId, mainId, new BigDecimal("1.000")
                        )),
                        returnId,
                        "Test return",
                        userId.toString()
                )
        );

        assertEquals(new BigDecimal("10.000"), mainStock.getQuantityOnHand());
        verify(movementRepository, never()).save(any(StockMovement.class));
    }

    @Test
    void rejectsReturnWhenWarehouseCostIsNotInitialized() {
        ReflectionTestUtils.setField(
                secondaryStock,
                "costInitialized",
                false
        );

        assertThrows(
                ResourceConflictException.class,
                () -> service.dispatchSupplierReturnAllocations(
                        List.of(new SupplierReturnAllocation(
                                productId, secondaryId, new BigDecimal("1.000")
                        )),
                        returnId,
                        "Test return",
                        userId.toString()
                )
        );

        assertEquals(new BigDecimal("10.000"), secondaryStock.getQuantityOnHand());
        assertEquals(new BigDecimal("20.000"), balance.getQuantityOnHand());

        verify(movementRepository, never()).save(any(StockMovement.class));
    }

    @Test
    void rejectsEmptyAllocationList() {
        assertThrows(
                ResourceConflictException.class,
                () -> service.dispatchSupplierReturnAllocations(
                        List.of(),
                        returnId,
                        "Test return",
                        userId.toString()
                )
        );

        verifyNoInteractions(warehouseStockRepository);
    }
}
