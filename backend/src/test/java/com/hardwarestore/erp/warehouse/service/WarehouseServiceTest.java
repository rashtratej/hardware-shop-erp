package com.hardwarestore.erp.warehouse.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.inventory.repository.InventoryBalanceRepository;
import com.hardwarestore.erp.warehouse.dto.WarehouseRequest;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.repository.StockTransferRepository;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import com.hardwarestore.erp.warehouse.repository.WarehouseStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WarehouseServiceTest {

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private WarehouseStockRepository warehouseStockRepository;

    @Mock
    private StockTransferRepository stockTransferRepository;

    @Mock
    private InventoryBalanceRepository inventoryBalanceRepository;

    @Mock
    private AppUserRepository appUserRepository;

    @InjectMocks
    private WarehouseService service;

    private UUID userId;
    private UUID warehouseId;
    private AppUser user;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        warehouseId = UUID.randomUUID();

        user = mock(AppUser.class);
        lenient().when(user.getId()).thenReturn(userId);
        lenient().when(appUserRepository.findById(userId))
                .thenReturn(Optional.of(user));
    }

    private Warehouse warehouse(String code) {
        Warehouse warehouse = Warehouse.create(
                code, "Test Warehouse", null, userId
        );

        if ("MAIN".equalsIgnoreCase(code)) {
            return warehouse;
        }

        return warehouse;
    }

    private void stubWarehouseForUpdate(Warehouse warehouse) {
        when(warehouseRepository.findByIdForUpdate(warehouseId))
                .thenReturn(Optional.of(warehouse));
        lenient().when(warehouseRepository.save(any(Warehouse.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void createsWarehouseWithNormalizedCode() {
        when(warehouseRepository.existsByCodeIgnoreCase("WH-02"))
                .thenReturn(false);

        when(warehouseRepository.saveAndFlush(any(Warehouse.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(
                new WarehouseRequest(" wh-02 ", "Secondary Warehouse", "Test address"),
                userId.toString()
        );

        assertEquals("WH-02", response.code());
        assertEquals("Secondary Warehouse", response.name());
        assertEquals("Test address", response.address());
        assertTrue(response.active());

        verify(warehouseRepository).saveAndFlush(any(Warehouse.class));
    }

    @Test
    void rejectsDuplicateWarehouseCode() {
        when(warehouseRepository.existsByCodeIgnoreCase("WH-02"))
                .thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.create(
                        new WarehouseRequest("wh-02", "Duplicate", null),
                        userId.toString()
                )
        );

        verify(warehouseRepository, never())
                .saveAndFlush(any(Warehouse.class));
    }

    @Test
    void cannotDeactivateMainWarehouse() {
        Warehouse main = warehouse("MAIN");
        stubWarehouseForUpdate(main);

        assertThrows(
                ResourceConflictException.class,
                () -> service.deactivate(warehouseId)
        );

        verify(warehouseRepository, never()).save(any(Warehouse.class));
    }

    @Test
    void cannotDeactivateWarehouseContainingStock() {
        Warehouse secondary = warehouse("WH-02");
        stubWarehouseForUpdate(secondary);

        when(warehouseStockRepository.existsStockAboveQuantity(
                warehouseId, BigDecimal.ZERO
        )).thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.deactivate(warehouseId)
        );

        verify(stockTransferRepository, never())
                .existsDraftForWarehouse(any(UUID.class));
        verify(warehouseRepository, never()).save(any(Warehouse.class));
    }

    @Test
    void cannotDeactivateWarehouseWithDraftTransfers() {
        Warehouse secondary = warehouse("WH-02");
        stubWarehouseForUpdate(secondary);

        when(warehouseStockRepository.existsStockAboveQuantity(
                warehouseId, BigDecimal.ZERO
        )).thenReturn(false);

        when(stockTransferRepository.existsDraftForWarehouse(warehouseId))
                .thenReturn(true);

        assertThrows(
                ResourceConflictException.class,
                () -> service.deactivate(warehouseId)
        );

        verify(warehouseRepository, never()).save(any(Warehouse.class));
    }

    @Test
    void deactivatesEmptyWarehouseWithoutDraftTransfers() {
        Warehouse secondary = warehouse("WH-02");
        stubWarehouseForUpdate(secondary);

        when(warehouseStockRepository.existsStockAboveQuantity(
                warehouseId, BigDecimal.ZERO
        )).thenReturn(false);

        when(stockTransferRepository.existsDraftForWarehouse(warehouseId))
                .thenReturn(false);

        var response = service.deactivate(warehouseId);

        assertFalse(response.active());
        verify(warehouseRepository).save(secondary);
    }

    @Test
    void activatesInactiveWarehouse() {
        Warehouse secondary = warehouse("WH-02");
        secondary.changeActiveStatus(false);
        stubWarehouseForUpdate(secondary);

        var response = service.activate(warehouseId);

        assertTrue(response.active());
        verify(warehouseRepository).save(secondary);
    }
}
