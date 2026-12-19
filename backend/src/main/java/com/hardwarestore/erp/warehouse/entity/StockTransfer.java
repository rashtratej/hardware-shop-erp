package com.hardwarestore.erp.warehouse.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stock_transfers")
public class StockTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "transfer_number", nullable = false, unique = true, length = 40)
    private String transferNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_warehouse_id", nullable = false)
    private Warehouse sourceWarehouse;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destination_warehouse_id", nullable = false)
    private Warehouse destinationWarehouse;

    @Column(name = "status", nullable = false, length = 16)
    private String status;

    @Column(name = "note")
    private String note;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "completed_by")
    private UUID completedBy;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected StockTransfer() {}

    public static StockTransfer create(
            String transferNumber,
            Warehouse sourceWarehouse,
            Warehouse destinationWarehouse,
            String note,
            UUID createdBy
    ) {
        if (sourceWarehouse.getId().equals(destinationWarehouse.getId())) {
            throw new IllegalArgumentException(
                    "Source and destination warehouses must be different"
            );
        }

        StockTransfer transfer = new StockTransfer();
        transfer.transferNumber = transferNumber;
        transfer.sourceWarehouse = sourceWarehouse;
        transfer.destinationWarehouse = destinationWarehouse;
        transfer.status = "DRAFT";
        transfer.note = note;
        transfer.createdBy = createdBy;
        return transfer;
    }

    public void complete(UUID completedBy) {
        requireDraft();
        this.status = "COMPLETED";
        this.completedBy = completedBy;
        this.completedAt = Instant.now();
    }

    public void cancel() {
        requireDraft();
        this.status = "CANCELLED";
    }

    public void reverse() {
        if (!"COMPLETED".equals(status)) {
            throw new IllegalStateException(
                    "Only completed transfers can be reversed"
            );
        }
        // Preserve original completion metadata. Reversal actor and time
        // are recorded in the immutable stock movement ledger.
        this.status = "REVERSED";
    }

    private void requireDraft() {
        if (!"DRAFT".equals(status)) {
            throw new IllegalStateException(
                    "Only draft transfers can be changed"
            );
        }
    }

    public UUID getId() { return id; }
    public String getTransferNumber() { return transferNumber; }
    public Warehouse getSourceWarehouse() { return sourceWarehouse; }
    public Warehouse getDestinationWarehouse() { return destinationWarehouse; }
    public String getStatus() { return status; }
    public String getNote() { return note; }
    public UUID getCreatedBy() { return createdBy; }
    public UUID getCompletedBy() { return completedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
}
