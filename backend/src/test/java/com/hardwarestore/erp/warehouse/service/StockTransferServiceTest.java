package com.hardwarestore.erp.warehouse.service;

import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.entity.UnitOfMeasurement;
import com.hardwarestore.erp.catalogue.repository.ProductRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.inventory.entity.InventoryBalance;
import com.hardwarestore.erp.inventory.entity.StockMovement;
import com.hardwarestore.erp.inventory.repository.InventoryBalanceRepository;
import com.hardwarestore.erp.inventory.repository.StockMovementRepository;
import com.hardwarestore.erp.warehouse.dto.StockTransferLineRequest;
import com.hardwarestore.erp.warehouse.dto.StockTransferRequest;
import com.hardwarestore.erp.warehouse.entity.StockTransfer;
import com.hardwarestore.erp.warehouse.entity.StockTransferLine;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.entity.WarehouseStock;
import com.hardwarestore.erp.warehouse.entity.WarehouseStockId;
import com.hardwarestore.erp.warehouse.repository.StockTransferLineRepository;
import com.hardwarestore.erp.warehouse.repository.StockTransferRepository;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import com.hardwarestore.erp.warehouse.repository.WarehouseStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockTransferServiceTest {

    @Mock private StockTransferRepository transferRepository;
    @Mock private StockTransferLineRepository lineRepository;
    @Mock private StockTransferNumberService numberService;
    @Mock private WarehouseRepository warehouseRepository;
    @Mock private WarehouseStockRepository warehouseStockRepository;
    @Mock private ProductRepository productRepository;
    @Mock private InventoryBalanceRepository balanceRepository;
    @Mock private StockMovementRepository movementRepository;
    @Mock private AppUserRepository appUserRepository;

    @InjectMocks
    private StockTransferService service;

    private UUID userId;
    private UUID transferId;
    private UUID productId;
    private UUID sourceId;
    private UUID destinationId;

    private Warehouse source;
    private Warehouse destination;
    private Product product;
    private WarehouseStock sourceStock;
    private WarehouseStock destinationStock;
    private UnitOfMeasurement uom;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        transferId = UUID.randomUUID();
        productId = UUID.randomUUID();
        sourceId = UUID.randomUUID();
        destinationId = UUID.randomUUID();

        source = Warehouse.create("MAIN", "Main Warehouse", null, userId);
        destination = Warehouse.create("WH-02", "Secondary Warehouse", null, userId);

        ReflectionTestUtils.setField(source, "id", sourceId);
        ReflectionTestUtils.setField(destination, "id", destinationId);

        uom = mock(UnitOfMeasurement.class);
        lenient().when(uom.getQuantityScale()).thenReturn((short) 3);
        lenient().when(uom.getCode()).thenReturn("PCS");

        product = mock(Product.class);
        lenient().when(product.getId()).thenReturn(productId);
        lenient().when(product.getSku()).thenReturn("TEST-001");
        lenient().when(product.getName()).thenReturn("Test Product");
        lenient().when(product.getUom()).thenReturn(uom);

        sourceStock = WarehouseStock.create(source, product);
        sourceStock.receive(
                new BigDecimal("10.000"),
                new BigDecimal("100.0000")
        );

        destinationStock = WarehouseStock.create(destination, product);

        lenient().when(warehouseRepository.findByIdForUpdate(sourceId))
                .thenReturn(Optional.of(source));
        lenient().when(warehouseRepository.findByIdForUpdate(destinationId))
                .thenReturn(Optional.of(destination));

        lenient().when(productRepository.findActiveByIdForUpdate(productId))
                .thenReturn(Optional.of(product));

        lenient().when(balanceRepository.findByProductIdForUpdate(productId))
                .thenReturn(Optional.empty());

        lenient().when(numberService.next(any()))
                .thenReturn(new StockTransferNumberService.NumberedTransfer(
                        "2026-27", "ST/2026-27/000001"
                ));

        lenient().when(transferRepository.saveAndFlush(any(StockTransfer.class)))
                .thenAnswer(invocation -> {
                    StockTransfer transfer = invocation.getArgument(0);
                    ReflectionTestUtils.setField(transfer, "id", transferId);
                    return transfer;
                });

        lenient().when(lineRepository.saveAllAndFlush(anyList()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        lenient().when(warehouseStockRepository.findByIdForUpdate(any(WarehouseStockId.class)))
                .thenAnswer(invocation -> {
                    WarehouseStockId id = invocation.getArgument(0);
                    if (sourceId.equals(id.getWarehouseId())) {
                        return Optional.of(sourceStock);
                    }
                    if (destinationId.equals(id.getWarehouseId())) {
                        return Optional.of(destinationStock);
                    }
                    return Optional.empty();
                });

        lenient().when(warehouseStockRepository.saveAndFlush(any(WarehouseStock.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        lenient().when(movementRepository.save(any(StockMovement.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private StockTransferRequest request(String quantity) {
        return new StockTransferRequest(
                sourceId,
                destinationId,
                "Test transfer",
                List.of(new StockTransferLineRequest(
                        productId,
                        new BigDecimal(quantity)
                ))
        );
    }

    private StockTransfer createDraftForCompletion() {
        StockTransfer transfer = StockTransfer.create(
                "ST/2026-27/000001",
                source,
                destination,
                "Test transfer",
                userId
        );

        ReflectionTestUtils.setField(transfer, "id", transferId);

        StockTransferLine line = StockTransferLine.create(
                transfer,
                product,
                new BigDecimal("3.000"),
                new BigDecimal("100.0000")
        );

        when(transferRepository.findByIdForUpdate(transferId))
                .thenReturn(Optional.of(transfer));
        when(lineRepository.findByTransferIdOrderById(transferId))
                .thenReturn(new ArrayList<>(List.of(line)));

        return transfer;
    }

    @Test
    void createsDraftAndCapturesSourceCost() {
        StockTransfer transfer = service.createDraft(
                request("3.000"),
                userId.toString()
        );

        assertEquals("DRAFT", transfer.getStatus());
        assertEquals("ST/2026-27/000001", transfer.getTransferNumber());

        ArgumentCaptor<List<StockTransferLine>> captor =
                ArgumentCaptor.forClass(List.class);

        verify(lineRepository).saveAllAndFlush(captor.capture());

        assertEquals(1, captor.getValue().size());
        assertEquals(
                new BigDecimal("100.0000"),
                captor.getValue().get(0).getUnitCostSnapshot()
        );

        assertEquals(
                new BigDecimal("10.000"),
                sourceStock.getQuantityOnHand()
        );
    }

    @Test
    void rejectsDraftWhenSourceStockIsInsufficient() {
        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(request("11.000"), userId.toString())
        );

        verify(transferRepository).saveAndFlush(any(StockTransfer.class));
        verify(lineRepository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void rejectsTransferThatWouldConsumeMainReservations() {
        InventoryBalance balance = mock(InventoryBalance.class);
        when(balance.getQuantityReserved())
                .thenReturn(new BigDecimal("8.000"));

        when(balanceRepository.findByProductIdForUpdate(productId))
                .thenReturn(Optional.of(balance));

        assertThrows(
                ResourceConflictException.class,
                () -> service.createDraft(request("3.000"), userId.toString())
        );

        verify(lineRepository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void completesTransferAndRecordsPairedMovements() {
        StockTransfer transfer = createDraftForCompletion();

        StockTransfer completed = service.complete(
                transferId,
                userId.toString()
        );

        assertEquals("COMPLETED", completed.getStatus());
        assertEquals(new BigDecimal("7.000"), sourceStock.getQuantityOnHand());
        assertEquals(new BigDecimal("3.000"), destinationStock.getQuantityOnHand());
        assertEquals(new BigDecimal("100.0000"), destinationStock.getWeightedAverageCost());

        ArgumentCaptor<StockMovement> movementCaptor =
                ArgumentCaptor.forClass(StockMovement.class);

        verify(movementRepository, times(2)).save(movementCaptor.capture());

        List<StockMovement> movements = movementCaptor.getAllValues();

        assertEquals("OUT", movements.get(0).getMovementType());
        assertEquals(new BigDecimal("-3.000"), movements.get(0).getQuantityChange());
        assertEquals(source, movements.get(0).getWarehouse());

        assertEquals("IN", movements.get(1).getMovementType());
        assertEquals(new BigDecimal("3.000"), movements.get(1).getQuantityChange());
        assertEquals(destination, movements.get(1).getWarehouse());

        assertEquals("STOCK_TRANSFER", movements.get(0).getReferenceType());
        assertEquals(transferId, movements.get(0).getReferenceId());
    }

    @Test
    void rejectsCompletionWhenMainReservationsWouldBeConsumed() {
        StockTransfer transfer = createDraftForCompletion();

        InventoryBalance balance = mock(InventoryBalance.class);
        when(balance.getQuantityReserved())
                .thenReturn(new BigDecimal("8.000"));

        when(balanceRepository.findByProductIdForUpdate(productId))
                .thenReturn(Optional.of(balance));

        assertThrows(
                ResourceConflictException.class,
                () -> service.complete(transferId, userId.toString())
        );

        assertEquals("DRAFT", transfer.getStatus());
        assertEquals(new BigDecimal("10.000"), sourceStock.getQuantityOnHand());
        assertEquals(BigDecimal.ZERO.setScale(3), destinationStock.getQuantityOnHand());
        verify(movementRepository, never()).save(any(StockMovement.class));
    }

    @Test
    void reversesCompletedTransferAtDestinationCurrentCost() {
        StockTransfer transfer = createDraftForCompletion();
        transfer.complete(userId);

        sourceStock.issue(new BigDecimal("3.000"));
        destinationStock.receive(
                new BigDecimal("3.000"),
                new BigDecimal("100.0000")
        );

        // A subsequent receipt changes the destination's carrying cost.
        destinationStock.receive(
                new BigDecimal("3.000"),
                new BigDecimal("160.0000")
        );

        // Destination now contains 6 units at WAC 130.
        StockTransfer reversed = service.reverse(
                transferId,
                userId.toString()
        );

        assertEquals("REVERSED", reversed.getStatus());
        assertEquals(new BigDecimal("10.000"), sourceStock.getQuantityOnHand());
        assertEquals(new BigDecimal("3.000"), destinationStock.getQuantityOnHand());

        ArgumentCaptor<StockMovement> movementCaptor =
                ArgumentCaptor.forClass(StockMovement.class);

        verify(movementRepository, times(2)).save(movementCaptor.capture());

        List<StockMovement> movements = movementCaptor.getAllValues();

        assertEquals("STOCK_TRANSFER_REVERSAL", movements.get(0).getReferenceType());
        assertEquals("OUT", movements.get(0).getMovementType());
        assertEquals(new BigDecimal("-3.000"), movements.get(0).getQuantityChange());
        assertEquals(new BigDecimal("130.0000"), movements.get(0).getUnitCost());

        assertEquals("IN", movements.get(1).getMovementType());
        assertEquals(new BigDecimal("3.000"), movements.get(1).getQuantityChange());
        assertEquals(new BigDecimal("130.0000"), movements.get(1).getUnitCost());

        assertEquals(new BigDecimal("109.0000"), sourceStock.getWeightedAverageCost());
    }

    @Test
    void reversesCompletedTransferWhenDestinationWarehouseIsInactive() {
        StockTransfer transfer = createDraftForCompletion();
        transfer.complete(userId);

        sourceStock.issue(new BigDecimal("3.000"));
        destinationStock.receive(
                new BigDecimal("3.000"),
                new BigDecimal("100.0000")
        );

        // A completed transfer remains reversible after warehouse deactivation.
        destination.changeActiveStatus(false);

        StockTransfer reversed = service.reverse(
                transferId,
                userId.toString()
        );

        assertEquals("REVERSED", reversed.getStatus());
        assertEquals(new BigDecimal("10.000"), sourceStock.getQuantityOnHand());
        assertEquals(BigDecimal.ZERO.setScale(3), destinationStock.getQuantityOnHand());

        verify(warehouseRepository).findByIdForUpdate(sourceId);
        verify(warehouseRepository).findByIdForUpdate(destinationId);

        ArgumentCaptor<StockMovement> movementCaptor =
                ArgumentCaptor.forClass(StockMovement.class);

        verify(movementRepository, times(2)).save(movementCaptor.capture());

        List<StockMovement> movements = movementCaptor.getAllValues();
        assertEquals(destination, movements.get(0).getWarehouse());
        assertEquals(source, movements.get(1).getWarehouse());
    }

    @Test
    void rejectsReversalWhenDestinationStockIsInsufficient() {
        StockTransfer transfer = createDraftForCompletion();
        transfer.complete(userId);

        assertThrows(
                ResourceConflictException.class,
                () -> service.reverse(transferId, userId.toString())
        );

        assertEquals("COMPLETED", transfer.getStatus());
        assertEquals(new BigDecimal("10.000"), sourceStock.getQuantityOnHand());
        verify(movementRepository, never()).save(any(StockMovement.class));
    }
}
