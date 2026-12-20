
package com.hardwarestore.erp.accounting.repository;

import com.hardwarestore.erp.accounting.entity.ShopSettings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface ShopSettingsRepository
        extends JpaRepository<ShopSettings, Short> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM ShopSettings s WHERE s.id = 1")
    Optional<ShopSettings> findSingletonForUpdate();
}
