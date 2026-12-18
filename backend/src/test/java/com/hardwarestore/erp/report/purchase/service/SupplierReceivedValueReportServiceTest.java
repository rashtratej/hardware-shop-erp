package com.hardwarestore.erp.report.purchase.service;

import com.hardwarestore.erp.report.purchase.dto.SupplierReceivedValueResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SupplierReceivedValueReportServiceTest {

    @Mock
    private NamedParameterJdbcTemplate jdbcTemplate;

    @InjectMocks
    private SupplierReceivedValueReportService service;

    @Test
    void returnsSupplierReceivedValueReport() {
        UUID supplierId = UUID.randomUUID();

        SupplierReceivedValueResponse expected =
                new SupplierReceivedValueResponse(
                        supplierId,
                        "Test Supplier",
                        "27ABCDE1234F1Z5",
                        2L,
                        new BigDecimal("15.000"),
                        new BigDecimal("1500.00"),
                        new BigDecimal("270.00"),
                        new BigDecimal("1770.00")
                );

        when(jdbcTemplate.query(
                anyString(),
                any(MapSqlParameterSource.class),
                any(RowMapper.class)
        )).thenReturn(List.of(expected));

        List<SupplierReceivedValueResponse> result =
                service.getReceivedValue(null, null, null);

        assertEquals(1, result.size());
        assertEquals(supplierId, result.get(0).supplierId());
        assertEquals("Test Supplier", result.get(0).supplierName());
        assertEquals(2L, result.get(0).receiptCount());
        assertEquals(
                new BigDecimal("1500.00"),
                result.get(0).taxableReceivedValue()
        );
        assertEquals(
                new BigDecimal("270.00"),
                result.get(0).gstReceivedValue()
        );
        assertEquals(
                new BigDecimal("1770.00"),
                result.get(0).grossReceivedValue()
        );
    }

    @Test
    void appliesDateRangeAndSupplierFilter() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        UUID supplierId = UUID.randomUUID();

        when(jdbcTemplate.query(
                anyString(),
                any(MapSqlParameterSource.class),
                any(RowMapper.class)
        )).thenReturn(List.of());

        service.getReceivedValue(from, to, supplierId);

        ArgumentCaptor<String> sqlCaptor =
                ArgumentCaptor.forClass(String.class);

        ArgumentCaptor<MapSqlParameterSource> paramsCaptor =
                ArgumentCaptor.forClass(MapSqlParameterSource.class);

        verify(jdbcTemplate).query(
                sqlCaptor.capture(),
                paramsCaptor.capture(),
                any(RowMapper.class)
        );

        String sql = sqlCaptor.getValue();
        MapSqlParameterSource params = paramsCaptor.getValue();

        assertTrue(sql.contains("gr.receipt_date >= :fromDate"));
        assertTrue(sql.contains("gr.receipt_date <= :toDate"));
        assertTrue(sql.contains("s.id = :supplierId"));

        assertEquals(from, params.getValue("fromDate"));
        assertEquals(to, params.getValue("toDate"));
        assertEquals(supplierId, params.getValue("supplierId"));
    }

    @Test
    void rejectsFromDateAfterToDate() {
        LocalDate from = LocalDate.of(2026, 11, 30);
        LocalDate to = LocalDate.of(2026, 11, 1);

        assertThrows(
                RuntimeException.class,
                () -> service.getReceivedValue(from, to, null)
        );

        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void supportsFromDateWithoutToDate() {
        LocalDate from = LocalDate.of(2026, 11, 1);

        when(jdbcTemplate.query(
                anyString(),
                any(MapSqlParameterSource.class),
                any(RowMapper.class)
        )).thenReturn(List.of());

        service.getReceivedValue(from, null, null);

        ArgumentCaptor<String> sqlCaptor =
                ArgumentCaptor.forClass(String.class);

        ArgumentCaptor<MapSqlParameterSource> paramsCaptor =
                ArgumentCaptor.forClass(MapSqlParameterSource.class);

        verify(jdbcTemplate).query(
                sqlCaptor.capture(),
                paramsCaptor.capture(),
                any(RowMapper.class)
        );

        assertTrue(
                sqlCaptor.getValue().contains(
                        "gr.receipt_date >= :fromDate"
                )
        );

        assertFalse(
                sqlCaptor.getValue().contains(
                        "gr.receipt_date <= :toDate"
                )
        );

        assertEquals(from, paramsCaptor.getValue().getValue("fromDate"));
    }

    @Test
    void supportsSupplierFilterWithoutDateRange() {
        UUID supplierId = UUID.randomUUID();

        when(jdbcTemplate.query(
                anyString(),
                any(MapSqlParameterSource.class),
                any(RowMapper.class)
        )).thenReturn(List.of());

        service.getReceivedValue(null, null, supplierId);

        ArgumentCaptor<MapSqlParameterSource> paramsCaptor =
                ArgumentCaptor.forClass(MapSqlParameterSource.class);

        verify(jdbcTemplate).query(
                anyString(),
                paramsCaptor.capture(),
                any(RowMapper.class)
        );

        assertEquals(
                supplierId,
                paramsCaptor.getValue().getValue("supplierId")
        );
    }
}
