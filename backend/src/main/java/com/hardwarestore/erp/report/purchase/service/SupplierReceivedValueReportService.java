package com.hardwarestore.erp.report.purchase.service;

import com.hardwarestore.erp.common.exception.ResourceConflictException;
import com.hardwarestore.erp.report.purchase.dto.SupplierReceivedValueResponse;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class SupplierReceivedValueReportService {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public SupplierReceivedValueReportService(
            NamedParameterJdbcTemplate jdbcTemplate
    ) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<SupplierReceivedValueResponse> getReceivedValue(
            LocalDate from,
            LocalDate to,
            UUID supplierId
    ) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new ResourceConflictException(
                    "'from' date must be on or before 'to' date"
            );
        }

        StringBuilder sql = new StringBuilder("""
                SELECT
                    s.id AS supplier_id,
                    s.name AS supplier_name,
                    s.gstin AS supplier_gstin,
                    COUNT(DISTINCT gr.id) AS receipt_count,
                    COALESCE(SUM(gri.received_quantity), 0) AS received_quantity,
                    COALESCE(SUM(
                        ROUND(gri.received_quantity * poi.unit_cost, 2)
                    ), 0) AS taxable_received_value,
                    COALESCE(SUM(
                        ROUND(
                            ROUND(gri.received_quantity * poi.unit_cost, 2)
                            * poi.gst_rate / 100,
                            2
                        )
                    ), 0) AS gst_received_value,
                    COALESCE(SUM(
                        ROUND(gri.received_quantity * poi.unit_cost, 2)
                        +
                        ROUND(
                            ROUND(gri.received_quantity * poi.unit_cost, 2)
                            * poi.gst_rate / 100,
                            2
                        )
                    ), 0) AS gross_received_value
                FROM goods_receipt_items gri
                JOIN goods_receipts gr
                    ON gr.id = gri.goods_receipt_id
                JOIN purchase_orders po
                    ON po.id = gr.purchase_order_id
                JOIN suppliers s
                    ON s.id = po.supplier_id
                JOIN purchase_order_items poi
                    ON poi.id = gri.purchase_order_item_id
                WHERE 1 = 1
                """);

        MapSqlParameterSource params = new MapSqlParameterSource();

        if (from != null) {
            sql.append(" AND gr.receipt_date >= :fromDate ");
            params.addValue("fromDate", from);
        }

        if (to != null) {
            sql.append(" AND gr.receipt_date <= :toDate ");
            params.addValue("toDate", to);
        }

        if (supplierId != null) {
            sql.append(" AND s.id = :supplierId ");
            params.addValue("supplierId", supplierId);
        }

        sql.append("""
                GROUP BY s.id, s.name, s.gstin
                ORDER BY s.name ASC
                """);

        return jdbcTemplate.query(
                sql.toString(),
                params,
                (rs, rowNum) -> new SupplierReceivedValueResponse(
                        rs.getObject("supplier_id", UUID.class),
                        rs.getString("supplier_name"),
                        rs.getString("supplier_gstin"),
                        rs.getLong("receipt_count"),
                        rs.getBigDecimal("received_quantity"),
                        rs.getBigDecimal("taxable_received_value"),
                        rs.getBigDecimal("gst_received_value"),
                        rs.getBigDecimal("gross_received_value")
                )
        );
    }
}
