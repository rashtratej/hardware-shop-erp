package com.hardwarestore.erp.warehouse.repository;

import com.hardwarestore.erp.warehouse.entity.Warehouse;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface WarehouseRepository
        extends JpaRepository<Warehouse, UUID> {

    Optional<Warehouse> findByCodeAndActiveTrue(String code);
}
