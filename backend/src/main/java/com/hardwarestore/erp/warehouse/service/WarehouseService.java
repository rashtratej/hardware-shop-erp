package com.hardwarestore.erp.warehouse.service;

import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.inventory.entity.InventoryBalance;
import com.hardwarestore.erp.inventory.repository.InventoryBalanceRepository;
import com.hardwarestore.erp.warehouse.dto.WarehouseRequest;
import com.hardwarestore.erp.warehouse.dto.WarehouseResponse;
import com.hardwarestore.erp.warehouse.dto.WarehouseStockResponse;
import com.hardwarestore.erp.warehouse.entity.Warehouse;
import com.hardwarestore.erp.warehouse.entity.WarehouseStock;
import com.hardwarestore.erp.warehouse.repository.StockTransferRepository;
import com.hardwarestore.erp.warehouse.repository.WarehouseRepository;
import com.hardwarestore.erp.warehouse.repository.WarehouseStockRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Service
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;
    private final WarehouseStockRepository warehouseStockRepository;
    private final StockTransferRepository stockTransferRepository;
    private final InventoryBalanceRepository inventoryBalanceRepository;
    private final AppUserRepository appUserRepository;

    public WarehouseService(
            WarehouseRepository warehouseRepository,
            WarehouseStockRepository warehouseStockRepository,
            StockTransferRepository stockTransferRepository,
            InventoryBalanceRepository inventoryBalanceRepository,
            AppUserRepository appUserRepository
    ) {
        this.warehouseRepository = warehouseRepository;
        this.warehouseStockRepository = warehouseStockRepository;
        this.stockTransferRepository = stockTransferRepository;
        this.inventoryBalanceRepository = inventoryBalanceRepository;
        this.appUserRepository = appUserRepository;
    }

    @Transactional
    public WarehouseResponse create(
            WarehouseRequest request,
            String username
    ) {
        String code = request.code().trim().toUpperCase();

        if (warehouseRepository.existsByCodeIgnoreCase(code)) {
            throw new ResourceConflictException(
                    "A warehouse with this code already exists"
            );
        }

        UUID createdBy = getAuthenticatedUserId(username);

        Warehouse warehouse = Warehouse.create(
                code,
                request.name(),
                request.address(),
                createdBy
        );

        try {
            return toResponse(warehouseRepository.saveAndFlush(warehouse));
        } catch (DataIntegrityViolationException exception) {
            throw new ResourceConflictException(
                    "A warehouse with this code already exists"
            );
        }
    }

    @Transactional(readOnly = true)
    public List<WarehouseResponse> getAll(boolean activeOnly) {
        List<Warehouse> warehouses = activeOnly
                ? warehouseRepository.findByActiveTrueOrderByCodeAsc()
                : warehouseRepository.findAllByOrderByCodeAsc();

        return warehouses.stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public WarehouseResponse getById(UUID id) {
        return toResponse(getWarehouse(id));
    }

    @Transactional(readOnly = true)
    public List<WarehouseStockResponse> getStock(
            UUID warehouseId,
            String search
    ) {
        Warehouse warehouse = getWarehouse(warehouseId);

        String normalizedSearch =
                search == null || search.isBlank()
                        ? ""
                        : search.trim();

        return warehouseStockRepository
                .findByWarehouseWithProduct(
                        warehouse.getId(),
                        normalizedSearch
                )
                .stream()
                .map(this::toStockResponse)
                .toList();
    }

    @Transactional
    public WarehouseResponse deactivate(UUID id) {
        Warehouse warehouse = warehouseRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Warehouse not found: " + id
                ));

        if ("MAIN".equalsIgnoreCase(warehouse.getCode())) {
            throw new ResourceConflictException(
                    "The MAIN warehouse cannot be deactivated"
            );
        }

        if (warehouseStockRepository
                .existsStockAboveQuantity(
                        id,
                        BigDecimal.ZERO
                )) {
            throw new ResourceConflictException(
                    "A warehouse containing stock cannot be deactivated"
            );
        }

        if (stockTransferRepository.existsDraftForWarehouse(id)) {
            throw new ResourceConflictException(
                    "A warehouse with draft stock transfers cannot be deactivated"
            );
        }

        warehouse.changeActiveStatus(false);
        return toResponse(warehouseRepository.save(warehouse));
    }

    @Transactional
    public WarehouseResponse activate(UUID id) {
        Warehouse warehouse = warehouseRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Warehouse not found: " + id
                ));

        warehouse.changeActiveStatus(true);
        return toResponse(warehouseRepository.save(warehouse));
    }

    private Warehouse getWarehouse(UUID id) {
        return warehouseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Warehouse not found: " + id
                ));
    }

    private WarehouseStockResponse toStockResponse(WarehouseStock stock) {
        BigDecimal reserved = BigDecimal.ZERO.setScale(3);

        if ("MAIN".equalsIgnoreCase(stock.getWarehouse().getCode())) {
            reserved = inventoryBalanceRepository
                    .findByProductId(stock.getProduct().getId())
                    .map(InventoryBalance::getQuantityReserved)
                    .orElse(reserved);
        }

        BigDecimal available = stock.getQuantityOnHand()
                .subtract(reserved)
                .max(BigDecimal.ZERO);

        return new WarehouseStockResponse(
                stock.getWarehouse().getId(),
                stock.getWarehouse().getCode(),
                stock.getProduct().getId(),
                stock.getProduct().getSku(),
                stock.getProduct().getName(),
                stock.getProduct().getUom().getCode(),
                stock.getQuantityOnHand(),
                reserved,
                available,
                stock.getWeightedAverageCost(),
                stock.isCostInitialized(),
                stock.getUpdatedAt()
        );
    }

    private WarehouseResponse toResponse(Warehouse warehouse) {
        return new WarehouseResponse(
                warehouse.getId(),
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getAddress(),
                warehouse.isActive(),
                warehouse.getCreatedAt(),
                warehouse.getUpdatedAt()
        );
    }

    private UUID getAuthenticatedUserId(String username) {
        UUID id;

        try {
            id = UUID.fromString(username);
        } catch (IllegalArgumentException exception) {
            throw new ResourceNotFoundException(
                    "Authenticated user not found"
            );
        }

        return appUserRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Authenticated user not found"
                ))
                .getId();
    }
}
