package com.hardwarestore.erp.warehouse.entity;

import com.hardwarestore.erp.catalogue.entity.Product;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WarehouseStockTest {

    private Warehouse warehouse;
    private Product product;

    @BeforeEach
    void setUp() {
        UUID warehouseId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();

        warehouse = mock(Warehouse.class);
        product = mock(Product.class);

        when(warehouse.getId()).thenReturn(warehouseId);
        when(product.getId()).thenReturn(productId);
    }

    private WarehouseStock stockWith(
            String quantity,
            String cost,
            boolean costInitialized
    ) {
        WarehouseStock stock = WarehouseStock.create(warehouse, product);

        ReflectionTestUtils.setField(
                stock, "quantityOnHand", new BigDecimal(quantity)
        );
        ReflectionTestUtils.setField(
                stock, "weightedAverageCost", new BigDecimal(cost)
        );
        ReflectionTestUtils.setField(
                stock, "costInitialized", costInitialized
        );

        return stock;
    }

    @Test
    void receivingIntoEmptyWarehouseInitializesCost() {
        WarehouseStock stock = WarehouseStock.create(warehouse, product);

        stock.receive(
                new BigDecimal("10.000"),
                new BigDecimal("125.5000")
        );

        assertEquals(new BigDecimal("10.000"), stock.getQuantityOnHand());
        assertEquals(new BigDecimal("125.5000"), stock.getWeightedAverageCost());
        assertTrue(stock.isCostInitialized());
    }

    @Test
    void receivingStockRecalculatesWeightedAverageCost() {
        WarehouseStock stock = stockWith(
                "10.000", "100.0000", true
        );

        stock.receive(
                new BigDecimal("5.000"),
                new BigDecimal("130.0000")
        );

        assertEquals(new BigDecimal("15.000"), stock.getQuantityOnHand());
        assertEquals(new BigDecimal("110.0000"), stock.getWeightedAverageCost());
        assertTrue(stock.isCostInitialized());
    }

    @Test
    void issuingStockReturnsCurrentCostAndReducesQuantity() {
        WarehouseStock stock = stockWith(
                "10.000", "125.5000", true
        );

        BigDecimal issuedCost = stock.issue(
                new BigDecimal("3.000")
        );

        assertEquals(new BigDecimal("125.5000"), issuedCost);
        assertEquals(new BigDecimal("7.000"), stock.getQuantityOnHand());
        assertEquals(new BigDecimal("125.5000"), stock.getWeightedAverageCost());
    }

    @Test
    void rejectsIssueWhenCostIsNotInitialized() {
        WarehouseStock stock = stockWith(
                "10.000", "0.0000", false
        );

        assertThrows(
                IllegalStateException.class,
                () -> stock.issue(new BigDecimal("1.000"))
        );
    }

    @Test
    void rejectsIssueWhenQuantityIsInsufficient() {
        WarehouseStock stock = stockWith(
                "2.000", "100.0000", true
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> stock.issue(new BigDecimal("3.000"))
        );
    }

    @Test
    void uncostedReceiptDoesNotFalselyInitializeExistingStock() {
        WarehouseStock stock = stockWith(
                "10.000", "0.0000", false
        );

        stock.receive(
                new BigDecimal("5.000"),
                new BigDecimal("120.0000")
        );

        assertEquals(new BigDecimal("15.000"), stock.getQuantityOnHand());
        assertEquals(new BigDecimal("0.0000"), stock.getWeightedAverageCost());
        assertFalse(stock.isCostInitialized());
    }

    @Test
    void openingCostCanBeInitializedOnlyOnce() {
        WarehouseStock stock = stockWith(
                "10.000", "0.0000", false
        );

        stock.initializeOpeningCost(new BigDecimal("90.12345"));

        assertEquals(new BigDecimal("90.1235"), stock.getWeightedAverageCost());
        assertTrue(stock.isCostInitialized());

        assertThrows(
                IllegalStateException.class,
                () -> stock.initializeOpeningCost(new BigDecimal("100.0000"))
        );
    }

    @Test
    void rejectsZeroOrNegativeReceivedQuantity() {
        WarehouseStock stock = WarehouseStock.create(warehouse, product);

        assertThrows(
                IllegalArgumentException.class,
                () -> stock.receive(BigDecimal.ZERO, new BigDecimal("100"))
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> stock.receive(new BigDecimal("-1"), new BigDecimal("100"))
        );
    }
}
