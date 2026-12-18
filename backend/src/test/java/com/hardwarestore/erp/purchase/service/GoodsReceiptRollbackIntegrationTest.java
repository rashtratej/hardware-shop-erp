package com.hardwarestore.erp.purchase.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.catalogue.entity.GstRate;
import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.catalogue.entity.UnitOfMeasurement;
import com.hardwarestore.erp.catalogue.repository.GstRateRepository;
import com.hardwarestore.erp.catalogue.repository.UnitOfMeasurementRepository;
import com.hardwarestore.erp.inventory.service.InventoryService;
import com.hardwarestore.erp.purchase.dto.GoodsReceiptItemRequest;
import com.hardwarestore.erp.purchase.dto.GoodsReceiptRequest;
import com.hardwarestore.erp.purchase.entity.*;
import com.hardwarestore.erp.supplier.dto.SupplierRequest;
import com.hardwarestore.erp.supplier.entity.Supplier;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest
class GoodsReceiptRollbackIntegrationTest {

    @Autowired
    private GoodsReceiptService goodsReceiptService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private UnitOfMeasurementRepository uomRepository;

    @Autowired
    private GstRateRepository gstRateRepository;

    @MockitoBean
    private InventoryService inventoryService;

    @Test
    void create_rollsBackReceiptAndPurchaseOrderChanges_whenInventoryPostingFails() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        Fixture fixture = tx.execute(status -> createFixture());

        assertNotNull(fixture);

        doThrow(new IllegalStateException("Simulated inventory posting failure"))
                .when(inventoryService)
                .receivePurchaseGoods(
                        any(UUID.class),
                        any(BigDecimal.class),
                        any(BigDecimal.class),
                        any(UUID.class),
                        anyString(),
                        anyString()
                );

        GoodsReceiptRequest request = new GoodsReceiptRequest(
                LocalDate.now(),
                "TEST-DELIVERY-NOTE",
                "Rollback integration test",
                List.of(new GoodsReceiptItemRequest(
                        fixture.purchaseOrderItemId(),
                        new BigDecimal("2")
                ))
        );

        assertThrows(
                IllegalStateException.class,
                () -> goodsReceiptService.create(
                        fixture.purchaseOrderId(),
                        request,
                        fixture.userId().toString()
                )
        );

        verify(inventoryService, times(1))
                .receivePurchaseGoods(
                        any(UUID.class),
                        any(BigDecimal.class),
                        any(BigDecimal.class),
                        any(UUID.class),
                        anyString(),
                        anyString()
                );

        // Read the database in a new transaction after the service rollback.
        tx.executeWithoutResult(status -> {
            Long receiptCount = entityManager.createQuery(
                            """
                            select count(gr)
                            from GoodsReceipt gr
                            where gr.purchaseOrder.id = :poId
                            """,
                            Long.class
                    ).setParameter("poId", fixture.purchaseOrderId())
                    .getSingleResult();

            Long receiptItemCount = entityManager.createQuery(
                            """
                            select count(gri)
                            from GoodsReceiptItem gri
                            where gri.goodsReceipt.purchaseOrder.id = :poId
                            """,
                            Long.class
                    ).setParameter("poId", fixture.purchaseOrderId())
                    .getSingleResult();

            PurchaseOrder order = entityManager.find(
                    PurchaseOrder.class,
                    fixture.purchaseOrderId()
            );

            PurchaseOrderItem orderItem = entityManager.find(
                    PurchaseOrderItem.class,
                    fixture.purchaseOrderItemId()
            );

            assertEquals(0L, receiptCount);
            assertEquals(0L, receiptItemCount);
            assertEquals(PurchaseOrderStatus.APPROVED, order.getStatus());
            assertEquals(
                    0,
                    BigDecimal.ZERO.setScale(3)
                            .compareTo(orderItem.getReceivedQuantity())
            );
        });
    }

    private Fixture createFixture() {
        UUID userId = UUID.randomUUID();

        AppUser user = AppUser.createAdmin(
                "rollback-test-" + UUID.randomUUID() + "@example.test",
                "Rollback Test User",
                "test-password-hash"
        );
        entityManager.persist(user);
        entityManager.flush();

        userId = user.getId();

        Supplier supplier = Supplier.create(
                new SupplierRequest(
                        "Rollback Test Supplier",
                        null, null, null, null,
                        null, null, null, null, null, null, null
                ),
                userId
        );
        entityManager.persist(supplier);

        UnitOfMeasurement uom = uomRepository
                .findAllByActiveTrueOrderByDisplayNameAsc()
                .stream()
                .filter(value -> "PCS".equalsIgnoreCase(value.getCode()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Active PCS UOM not found in test database"
                ));

        GstRate gstRate = gstRateRepository
                .findAllByActiveTrueOrderByGstRateAsc()
                .stream()
                .filter(value -> value.getGstRate()
                        .compareTo(BigDecimal.ZERO) == 0)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "Active 0% GST rate not found in test database"
                ));

        Product product = Product.create(
                "ROLLBACK-" + UUID.randomUUID(),
                "Rollback Test Product",
                "Integration test fixture",
                "00000000",
                null,
                uom,
                gstRate,
                new BigDecimal("0.000"),
                new BigDecimal("10.00"),
                userId
        );
        entityManager.persist(product);

        LocalDate today = LocalDate.now();

        PurchaseOrder order = PurchaseOrder.create(
                supplier,
                today,
                today.plusDays(7),
                "Rollback integration test",
                userId
        );

        order.updateTotals(
                new BigDecimal("50.00"),
                new BigDecimal("0.00"),
                new BigDecimal("50.00")
        );

        order.submitForApproval();
        order.approve(userId);

        entityManager.persist(order);
        entityManager.flush();

        PurchaseOrderItem orderItem = PurchaseOrderItem.create(
                order,
                product,
                new BigDecimal("5.000"),
                new BigDecimal("10.00"),
                new BigDecimal("0.00"),
                new BigDecimal("50.00"),
                new BigDecimal("0.00"),
                new BigDecimal("50.00")
        );

        entityManager.persist(orderItem);
        entityManager.flush();

        return new Fixture(userId, order.getId(), orderItem.getId());
    }

    private record Fixture(
            UUID userId,
            UUID purchaseOrderId,
            UUID purchaseOrderItemId
    ) {
    }
}