package com.hardwarestore.erp.inventory.repository;

import com.hardwarestore.erp.catalogue.entity.Product;
import com.hardwarestore.erp.inventory.entity.InventoryBalance;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface InventoryProductRepository
        extends Repository<Product, UUID> {

    @EntityGraph(attributePaths = {"uom"})
    @Query(
            value = """
                    SELECT p
                    FROM Product p
                    LEFT JOIN InventoryBalance b ON b.product = p
                    WHERE p.active = true
                      AND (
                          :search = ''
                                              OR LOWER(p.sku) LIKE CONCAT('%', LOWER(:search), '%')
                                              OR LOWER(p.name) LIKE CONCAT('%', LOWER(:search), '%')
                      )
                      AND (
                          :lowStock = false
                          OR COALESCE(b.quantityOnHand, 0)
                             - COALESCE(b.quantityReserved, 0)
                             <= p.reorderLevel
                      )
                    """,
            countQuery = """
                    SELECT COUNT(p)
                    FROM Product p
                    LEFT JOIN InventoryBalance b ON b.product = p
                    WHERE p.active = true
                      AND (
                          :search IS NULL
                          OR LOWER(p.sku) LIKE LOWER(CONCAT('%', :search, '%'))
                          OR LOWER(p.name) LIKE LOWER(CONCAT('%', :search, '%'))
                      )
                      AND (
                          :lowStock = false
                          OR COALESCE(b.quantityOnHand, 0)
                             - COALESCE(b.quantityReserved, 0)
                             <= p.reorderLevel
                      )
                    """
    )
    Page<Product> findInventoryProducts(
            @Param("search") String search,
            @Param("lowStock") boolean lowStock,
            Pageable pageable
    );
}
