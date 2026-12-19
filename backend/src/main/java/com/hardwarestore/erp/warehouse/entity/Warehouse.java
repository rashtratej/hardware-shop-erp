package com.hardwarestore.erp.warehouse.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "warehouses")
public class Warehouse {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 30)
    private String code;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "address")
    private String address;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "created_at", insertable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", insertable = false)
    private Instant updatedAt;

    protected Warehouse() {}

    public static Warehouse create(
            String code,
            String name,
            String address,
            UUID createdBy
    ) {
        Warehouse warehouse = new Warehouse();
        warehouse.code = code.trim().toUpperCase();
        warehouse.name = name.trim();
        warehouse.address = address == null || address.isBlank()
                ? null
                : address.trim();
        warehouse.active = true;
        warehouse.createdBy = createdBy;
        return warehouse;
    }

    public void changeActiveStatus(boolean active) {
        if ("MAIN".equalsIgnoreCase(code) && !active) {
            throw new IllegalStateException(
                    "The MAIN warehouse cannot be deactivated"
            );
        }
        this.active = active;
    }

    public UUID getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getAddress() { return address; }
    public boolean isActive() { return active; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
