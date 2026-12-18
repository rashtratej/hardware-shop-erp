package com.hardwarestore.erp.inventory.repository;

import com.hardwarestore.erp.inventory.entity.OpeningCostInitialization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OpeningCostInitializationRepository
        extends JpaRepository<OpeningCostInitialization, UUID> {
}