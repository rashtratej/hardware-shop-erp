package com.hardwarestore.erp.warehouse.entity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class StockTransferTest {

    private Warehouse source;
    private Warehouse destination;
    private UUID userId;

    @BeforeEach
    void setUp() {
        source = Warehouse.create(
                "MAIN", "Main Warehouse", null, UUID.randomUUID()
        );
        destination = Warehouse.create(
                "WH-02", "Secondary Warehouse", null, UUID.randomUUID()
        );

        ReflectionTestUtils.setField(source, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(destination, "id", UUID.randomUUID());

        userId = UUID.randomUUID();
    }

    private StockTransfer draft() {
        return StockTransfer.create(
                "ST/2026-27/000001",
                source,
                destination,
                "Test transfer",
                userId
        );
    }

    @Test
    void createsDraftWithCorrectWarehouseAndCreator() {
        StockTransfer transfer = draft();

        assertEquals("DRAFT", transfer.getStatus());
        assertEquals("ST/2026-27/000001", transfer.getTransferNumber());
        assertEquals(source, transfer.getSourceWarehouse());
        assertEquals(destination, transfer.getDestinationWarehouse());
        assertEquals(userId, transfer.getCreatedBy());
    }

    @Test
    void rejectsTransferBetweenSameWarehouse() {
        assertThrows(
                IllegalArgumentException.class,
                () -> StockTransfer.create(
                        "ST/2026-27/000002",
                        source,
                        source,
                        null,
                        userId
                )
        );
    }

    @Test
    void completesDraftAndCapturesCompletionMetadata() {
        StockTransfer transfer = draft();
        UUID completedBy = UUID.randomUUID();

        transfer.complete(completedBy);

        assertEquals("COMPLETED", transfer.getStatus());
        assertEquals(completedBy, transfer.getCompletedBy());
        assertNotNull(transfer.getCompletedAt());
    }

    @Test
    void cancelsDraft() {
        StockTransfer transfer = draft();

        transfer.cancel();

        assertEquals("CANCELLED", transfer.getStatus());
    }

    @Test
    void cannotCancelCompletedTransfer() {
        StockTransfer transfer = draft();
        transfer.complete(userId);

        assertThrows(
                IllegalStateException.class,
                transfer::cancel
        );
    }

    @Test
    void reversesCompletedTransferAndPreservesCompletionMetadata() {
        StockTransfer transfer = draft();
        transfer.complete(userId);

        var originalCompletedAt = transfer.getCompletedAt();

        transfer.reverse();

        assertEquals("REVERSED", transfer.getStatus());
        assertEquals(userId, transfer.getCompletedBy());
        assertEquals(originalCompletedAt, transfer.getCompletedAt());
    }

    @Test
    void cannotReverseDraftOrCancelledTransfer() {
        StockTransfer draft = draft();

        assertThrows(
                IllegalStateException.class,
                draft::reverse
        );

        StockTransfer cancelled = draft();
        cancelled.cancel();

        assertThrows(
                IllegalStateException.class,
                cancelled::reverse
        );
    }

    @Test
    void cannotCompleteOrCancelTransferMoreThanOnce() {
        StockTransfer completed = draft();
        completed.complete(userId);

        assertThrows(
                IllegalStateException.class,
                () -> completed.complete(userId)
        );

        assertThrows(
                IllegalStateException.class,
                completed::cancel
        );

        StockTransfer cancelled = draft();
        cancelled.cancel();

        assertThrows(
                IllegalStateException.class,
                () -> cancelled.complete(userId)
        );
    }

    @Test
    void cannotReverseTransferTwice() {
        StockTransfer transfer = draft();
        transfer.complete(userId);
        transfer.reverse();

        assertThrows(
                IllegalStateException.class,
                transfer::reverse
        );
    }
}
