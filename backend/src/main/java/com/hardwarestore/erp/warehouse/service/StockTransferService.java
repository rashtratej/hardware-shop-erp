package com.hardwarestore.erp.warehouse.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.repository.ProductRepository;
import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.common.exception.ResourceNotFoundException;
import com.hardwarestore.erp.inventory.entity.InventoryBalance;
import com.hardwarestore.erp.inventory.entity.StockMovement;
import com.hardwarestore.erp.inventory.repository.InventoryBalanceRepository;
import com.hardwarestore.erp.inventory.repository.StockMovementRepository;
import com.hardwarestore.erp.warehouse.dto.StockTransferLineRequest;
import com.hardwarestore.erp.warehouse.dto.StockTransferLineResponse;
import com.hardwarestore.erp.warehouse.dto.StockTransferResponse;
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

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.UUID;

@Service
public class StockTransferService {

    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");

    private final StockTransferRepository transferRepository;
    private final StockTransferLineRepository lineRepository;
    private final StockTransferNumberService numberService;
    private final WarehouseRepository warehouseRepository;
    private final WarehouseStockRepository warehouseStockRepository;
    private final ProductRepository productRepository;
    private final InventoryBalanceRepository balanceRepository;
    private final StockMovementRepository movementRepository;
    private final AppUserRepository appUserRepository;

    public StockTransferService(
            StockTransferRepository transferRepository,
            StockTransferLineRepository lineRepository,
            StockTransferNumberService numberService,
            WarehouseRepository warehouseRepository,
            WarehouseStockRepository warehouseStockRepository,
            ProductRepository productRepository,
            InventoryBalanceRepository balanceRepository,
            StockMovementRepository movementRepository,
            AppUserRepository appUserRepository
    ) {
        this.transferRepository = transferRepository;
        this.lineRepository = lineRepository;
        this.numberService = numberService;
        this.warehouseRepository = warehouseRepository;
        this.warehouseStockRepository = warehouseStockRepository;
        this.productRepository = productRepository;
        this.balanceRepository = balanceRepository;
        this.movementRepository = movementRepository;
        this.appUserRepository = appUserRepository;
    }

    @Transactional
    public StockTransfer createDraft(
            StockTransferRequest request,
            String username
    ) {
        UUID userId = resolveUserId(username);

        WarehousePair warehouses = lockActiveWarehouses(
                request.sourceWarehouseId(),
                request.destinationWarehouseId()
        );

        Warehouse source = warehouses.source();
        Warehouse destination = warehouses.destination();

        if (source.getId().equals(destination.getId())) {
            throw new ResourceConflictException(
                    "Source and destination warehouses must be different"
            );
        }

        validateUniqueProducts(request.lines());

        List<StockTransferLineRequest> requestedLines =
                request.lines().stream()
                        .sorted(Comparator.comparing(
                                StockTransferLineRequest::productId
                        ))
                        .toList();

        List<Product> products = lockProducts(requestedLines);
        Map<UUID, BigDecimal> reservedByProduct =
                lockReservedBalances(products);

        StockTransferNumberService.NumberedTransfer number =
                numberService.next(LocalDate.now(INDIA_ZONE));

        StockTransfer transfer = StockTransfer.create(
                number.transferNumber(),
                source,
                destination,
                normalizeNote(request.note()),
                userId
        );

        transferRepository.saveAndFlush(transfer);

        List<StockTransferLine> lines = new ArrayList<>();

        for (int i = 0; i < requestedLines.size(); i++) {
            StockTransferLineRequest lineRequest = requestedLines.get(i);
            Product product = products.get(i);

            BigDecimal quantity = normalizeQuantity(
                    lineRequest.quantity(),
                    product
            );

            WarehouseStock sourceStock = getLockedStock(
                    source,
                    product,
                    false
            );

            validateSourceStock(
                    source,
                    sourceStock,
                    quantity,
                    reservedByProduct.getOrDefault(
                            product.getId(), BigDecimal.ZERO
                    )
            );

            StockTransferLine line = StockTransferLine.create(
                    transfer,
                    product,
                    quantity,
                    sourceStock.getWeightedAverageCost()
            );

            lines.add(line);
        }

        try {
            lineRepository.saveAllAndFlush(lines);
        } catch (DataIntegrityViolationException exception) {
            throw new ResourceConflictException(
                    "Could not create stock transfer"
            );
        }

        return transfer;
    }

    @Transactional
    public StockTransfer complete(UUID transferId, String username) {
        StockTransfer transfer = getTransferForUpdate(transferId);

        if (!"DRAFT".equals(transfer.getStatus())) {
            throw new ResourceConflictException(
                    "Only draft transfers can be completed"
            );
        }

        WarehousePair warehouses = lockActiveWarehouses(
                transfer.getSourceWarehouse().getId(),
                transfer.getDestinationWarehouse().getId()
        );

        UUID userId = resolveUserId(username);

        List<StockTransferLine> lines =
                lineRepository.findByTransferIdOrderById(transferId);

        if (lines.isEmpty()) {
            throw new ResourceConflictException(
                    "Transfer has no lines"
            );
        }

        lines = sortLines(lines);

        List<Product> products = lockProductsForLines(lines);
        Map<UUID, BigDecimal> reservedByProduct =
                lockReservedBalances(products);

        for (int i = 0; i < lines.size(); i++) {
            StockTransferLine line = lines.get(i);
            Product product = products.get(i);

            WarehouseStock sourceStock = getLockedStock(
                    transfer.getSourceWarehouse(),
                    product,
                    false
            );

            WarehouseStock destinationStock = getLockedStock(
                    transfer.getDestinationWarehouse(),
                    product,
                    true
            );

            validateSourceStock(
                    transfer.getSourceWarehouse(),
                    sourceStock,
                    line.getQuantity(),
                    reservedByProduct.getOrDefault(
                            product.getId(), BigDecimal.ZERO
                    )
            );

            BigDecimal sourceCost = sourceStock.issue(line.getQuantity());

            destinationStock.receive(
                    line.getQuantity(),
                    sourceCost
            );

            line.captureUnitCostSnapshot(sourceCost);

            saveMovement(
                    product,
                    transfer.getSourceWarehouse(),
                    "OUT",
                    line.getQuantity().negate(),
                    "STOCK_TRANSFER",
                    transfer.getId(),
                    transfer.getTransferNumber(),
                    userId,
                    sourceCost
            );

            saveMovement(
                    product,
                    transfer.getDestinationWarehouse(),
                    "IN",
                    line.getQuantity(),
                    "STOCK_TRANSFER",
                    transfer.getId(),
                    transfer.getTransferNumber(),
                    userId,
                    sourceCost
            );
        }

        transfer.complete(userId);

        warehouseStockRepository.flush();
        lineRepository.flush();
        movementRepository.flush();

        return transfer;
    }

    @Transactional
    public StockTransfer cancel(UUID transferId) {
        StockTransfer transfer = getTransferForUpdate(transferId);

        try {
            transfer.cancel();
        } catch (IllegalStateException exception) {
            throw new ResourceConflictException(exception.getMessage());
        }

        return transfer;
    }

    @Transactional
    public StockTransfer reverse(UUID transferId, String username) {
        StockTransfer transfer = getTransferForUpdate(transferId);

        if (!"COMPLETED".equals(transfer.getStatus())) {
            throw new ResourceConflictException(
                    "Only completed transfers can be reversed"
            );
        }

        WarehousePair warehouses = lockWarehouses(
                transfer.getSourceWarehouse().getId(),
                transfer.getDestinationWarehouse().getId()
        );

        UUID userId = resolveUserId(username);

        List<StockTransferLine> lines =
                sortLines(lineRepository.findByTransferIdOrderById(transferId));

        List<Product> products = lockProductsForLines(lines);
        Map<UUID, BigDecimal> reservedByProduct =
                lockReservedBalances(products);

        for (int i = 0; i < lines.size(); i++) {
            StockTransferLine line = lines.get(i);
            Product product = products.get(i);

            // Reverse direction: issue from the original destination.
            WarehouseStock destinationStock = getLockedStock(
                    warehouses.destination(),
                    product,
                    false
            );

            WarehouseStock sourceStock = getLockedStock(
                    warehouses.source(),
                    product,
                    true
            );

            validateSourceStock(
                    warehouses.destination(),
                    destinationStock,
                    line.getQuantity(),
                    reservedByProduct.getOrDefault(
                            product.getId(), BigDecimal.ZERO
                    )
            );

            // Reverse at the destination's current carrying cost.
            BigDecimal reversalCost =
                    destinationStock.issue(line.getQuantity());

            sourceStock.receive(
                    line.getQuantity(),
                    reversalCost
            );

            saveMovement(
                    product,
                    warehouses.destination(),
                    "OUT",
                    line.getQuantity().negate(),
                    "STOCK_TRANSFER_REVERSAL",
                    transfer.getId(),
                    transfer.getTransferNumber(),
                    userId,
                    reversalCost
            );

            saveMovement(
                    product,
                    warehouses.source(),
                    "IN",
                    line.getQuantity(),
                    "STOCK_TRANSFER_REVERSAL",
                    transfer.getId(),
                    transfer.getTransferNumber(),
                    userId,
                    reversalCost
            );
        }

        try {
            transfer.reverse();
        } catch (IllegalStateException exception) {
            throw new ResourceConflictException(exception.getMessage());
        }

        warehouseStockRepository.flush();
        movementRepository.flush();

        return transfer;
    }

    @Transactional(readOnly = true)
    public StockTransferResponse getById(UUID transferId) {
        StockTransfer transfer = transferRepository
                .findDetailedById(transferId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Stock transfer not found"));

        return toResponse(transfer);
    }

    @Transactional(readOnly = true)
    public Page<StockTransferResponse> search(
            String status,
            UUID warehouseId,
            Pageable pageable
    ) {
        String normalizedStatus = status == null || status.isBlank()
                ? null
                : status.trim().toUpperCase();

        if (normalizedStatus != null
                && !Set.of("DRAFT", "COMPLETED", "CANCELLED", "REVERSED")
                        .contains(normalizedStatus)) {
            throw new ResourceConflictException("Invalid stock transfer status");
        }

        return transferRepository
                .search(normalizedStatus, warehouseId, pageable)
                .map(this::toResponse);
    }

    private StockTransferResponse toResponse(StockTransfer transfer) {
        List<StockTransferLineResponse> lines =
                lineRepository.findByTransferIdOrderById(transfer.getId())
                        .stream()
                        .map(line -> {
                            BigDecimal lineValue = line.getQuantity()
                                    .multiply(line.getUnitCostSnapshot())
                                    .setScale(2, RoundingMode.HALF_UP);

                            return new StockTransferLineResponse(
                                    line.getId(),
                                    line.getProduct().getId(),
                                    line.getProduct().getSku(),
                                    line.getProduct().getName(),
                                    line.getProduct().getUom().getCode(),
                                    line.getQuantity(),
                                    line.getUnitCostSnapshot(),
                                    lineValue
                            );
                        })
                        .toList();

        BigDecimal totalQuantity = lines.stream()
                .map(StockTransferLineResponse::quantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal totalValue = lines.stream()
                .map(StockTransferLineResponse::lineValue)
                .reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        Warehouse source = transfer.getSourceWarehouse();
        Warehouse destination = transfer.getDestinationWarehouse();

        return new StockTransferResponse(
                transfer.getId(),
                transfer.getTransferNumber(),
                source.getId(),
                source.getCode(),
                source.getName(),
                destination.getId(),
                destination.getCode(),
                destination.getName(),
                transfer.getStatus(),
                transfer.getNote(),
                transfer.getCreatedBy(),
                transfer.getCompletedBy(),
                transfer.getCreatedAt(),
                transfer.getCompletedAt(),
                lines,
                totalQuantity,
                totalValue
        );
    }

    private WarehousePair lockActiveWarehouses(
            UUID sourceId,
            UUID destinationId
    ) {
        if (sourceId.equals(destinationId)) {
            throw new ResourceConflictException(
                    "Source and destination warehouses must be different"
            );
        }

        UUID firstId = sourceId.compareTo(destinationId) < 0
                ? sourceId
                : destinationId;
        UUID secondId = sourceId.compareTo(destinationId) < 0
                ? destinationId
                : sourceId;

        Warehouse first = warehouseRepository.findByIdForUpdate(firstId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Warehouse not found: " + firstId));

        Warehouse second = warehouseRepository.findByIdForUpdate(secondId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Warehouse not found: " + secondId));

        Warehouse source = sourceId.equals(firstId) ? first : second;
        Warehouse destination = destinationId.equals(firstId) ? first : second;

        if (!source.isActive() || !destination.isActive()) {
            throw new ResourceConflictException(
                    "Both warehouses must be active"
            );
        }

        return new WarehousePair(source, destination);
    }

    private WarehousePair lockWarehouses(
            UUID sourceId,
            UUID destinationId
    ) {
        if (sourceId.equals(destinationId)) {
            throw new ResourceConflictException(
                    "Source and destination warehouses must be different"
            );
        }

        UUID firstId = sourceId.compareTo(destinationId) < 0
                ? sourceId
                : destinationId;
        UUID secondId = sourceId.compareTo(destinationId) < 0
                ? destinationId
                : sourceId;

        Warehouse first = warehouseRepository.findByIdForUpdate(firstId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Warehouse not found: " + firstId));

        Warehouse second = warehouseRepository.findByIdForUpdate(secondId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Warehouse not found: " + secondId));

        Warehouse source = sourceId.equals(firstId) ? first : second;
        Warehouse destination = destinationId.equals(firstId) ? first : second;

        return new WarehousePair(source, destination);
    }

    private record WarehousePair(
            Warehouse source,
            Warehouse destination
    ) {}

    private StockTransfer getTransferForUpdate(UUID transferId) {
        return transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Stock transfer not found"));
    }

    private UUID resolveUserId(String username) {
        try {
            return UUID.fromString(username);
        } catch (IllegalArgumentException ignored) {
            AppUser user = appUserRepository.findByEmailIgnoreCase(username)
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Authenticated user not found"
                            ));
            return user.getId();
        }
    }

    private List<Product> lockProducts(
            List<StockTransferLineRequest> requestedLines
    ) {
        List<Product> products = new ArrayList<>();

        for (StockTransferLineRequest line : requestedLines) {
            Product product = productRepository
                    .findActiveByIdForUpdate(line.productId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Active product not found: " + line.productId()
                            ));
            products.add(product);
        }

        return products;
    }

    private List<Product> lockProductsForLines(
            List<StockTransferLine> lines
    ) {
        List<Product> products = new ArrayList<>();

        for (StockTransferLine line : lines) {
            Product product = productRepository
                    .findActiveByIdForUpdate(line.getProduct().getId())
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Active product not found: "
                                            + line.getProduct().getId()
                            ));
            products.add(product);
        }

        return products;
    }

    private Map<UUID, BigDecimal> lockReservedBalances(
            List<Product> products
    ) {
        Map<UUID, BigDecimal> reservedByProduct = new HashMap<>();

        for (Product product : products) {
            InventoryBalance balance = balanceRepository
                    .findByProductIdForUpdate(product.getId())
                    .orElse(null);

            reservedByProduct.put(
                    product.getId(),
                    balance == null
                            ? BigDecimal.ZERO
                            : balance.getQuantityReserved()
            );
        }

        return reservedByProduct;
    }

    private void validateUniqueProducts(
            List<StockTransferLineRequest> lines
    ) {
        Set<UUID> productIds = new HashSet<>();

        for (StockTransferLineRequest line : lines) {
            if (!productIds.add(line.productId())) {
                throw new ResourceConflictException(
                        "A product can appear only once in a transfer"
                );
            }
        }
    }

    private List<StockTransferLine> sortLines(
            List<StockTransferLine> lines
    ) {
        return lines.stream()
                .sorted(Comparator.comparing(
                        line -> line.getProduct().getId()
                ))
                .toList();
    }

    private BigDecimal normalizeQuantity(
            BigDecimal quantity,
            Product product
    ) {
        try {
            BigDecimal normalized = quantity.setScale(
                    product.getUom().getQuantityScale(),
                    RoundingMode.UNNECESSARY
            );

            if (normalized.signum() <= 0) {
                throw new ResourceConflictException(
                        "Transfer quantity must be positive"
                );
            }

            return normalized;
        } catch (ArithmeticException exception) {
            throw new ResourceConflictException(
                    "Quantity precision exceeds the unit of measure precision for "
                            + product.getSku()
            );
        }
    }

    private WarehouseStock getLockedStock(
            Warehouse warehouse,
            Product product,
            boolean createIfMissing
    ) {
        WarehouseStockId id = new WarehouseStockId(
                warehouse.getId(),
                product.getId()
        );

        return warehouseStockRepository.findByIdForUpdate(id)
                .orElseGet(() -> {
                    if (!createIfMissing) {
                        throw new ResourceConflictException(
                                "No stock record exists for product "
                                        + product.getSku()
                                        + " in warehouse "
                                        + warehouse.getCode()
                        );
                    }

                    WarehouseStock stock =
                            WarehouseStock.create(warehouse, product);

                    return warehouseStockRepository.saveAndFlush(stock);
                });
    }

    private void validateSourceStock(
            Warehouse source,
            WarehouseStock stock,
            BigDecimal quantity,
            BigDecimal reserved
    ) {
        if (!stock.isCostInitialized()) {
            throw new ResourceConflictException(
                    "Stock cost is not initialized in warehouse "
                            + source.getCode()
            );
        }

        if (stock.getQuantityOnHand().compareTo(quantity) < 0) {
            throw new ResourceConflictException(
                    "Insufficient stock in warehouse "
                            + source.getCode()
            );
        }

        // Reservations are currently global and fulfilled from MAIN.
        // A transfer out of MAIN must not consume reserved quantities.
        if ("MAIN".equalsIgnoreCase(source.getCode())) {
            BigDecimal remaining = stock.getQuantityOnHand()
                    .subtract(quantity);

            if (remaining.compareTo(reserved) < 0) {
                throw new ResourceConflictException(
                        "Transfer would reduce MAIN stock below the reserved quantity"
                );
            }
        }
    }

    private void saveMovement(
            Product product,
            Warehouse warehouse,
            String movementType,
            BigDecimal quantityChange,
            String referenceType,
            UUID referenceId,
            String transferNumber,
            UUID createdBy,
            BigDecimal unitCost
    ) {
        movementRepository.save(
                StockMovement.create(
                        product,
                        warehouse,
                        movementType,
                        quantityChange,
                        referenceType,
                        referenceId,
                        "Transfer " + transferNumber,
                        createdBy,
                        unitCost
                )
        );
    }

    private String normalizeNote(String note) {
        return note == null || note.isBlank()
                ? null
                : note.trim();
    }
}
