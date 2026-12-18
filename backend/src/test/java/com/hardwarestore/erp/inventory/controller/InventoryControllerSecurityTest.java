package com.hardwarestore.erp.inventory.controller;

import com.hardwarestore.erp.config.SecurityConfig;
import com.hardwarestore.erp.config.RestAuthenticationEntryPoint;
import com.hardwarestore.erp.inventory.dto.InventoryResponse;
import com.hardwarestore.erp.inventory.service.InventoryService;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import com.hardwarestore.erp.auth.service.CustomUserDetailsService;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InventoryController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class
})
class InventoryControllerSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private InventoryService inventoryService;

    @MockitoBean
    private JwtDecoder jwtDecoder;



    @MockitoBean
    private CustomUserDetailsService userDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    private UUID productId;
    private InventoryResponse inventoryResponse;

    @BeforeEach
    void setUp() {
        productId = UUID.randomUUID();

        inventoryResponse = new InventoryResponse(
                productId,
                "TEST-SKU",
                "Test Product",
                "PCS",
                new BigDecimal("10.000"),
                BigDecimal.ZERO,
                new BigDecimal("10.000"),
                new BigDecimal("2.000"),
                false,
                Instant.parse("2026-11-27T00:00:00Z")
        );
    }

    @Test
    void unauthenticatedUserCannotReadInventory() throws Exception {
        mockMvc.perform(get("/api/v1/inventory/{productId}", productId))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(inventoryService);
    }

    @Test
    void staffCannotAdjustStock() throws Exception {
        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .with(user("staff@example.com").roles("STAFF"))
                        .contentType("application/json")
                        .content("""
                                {
                                  "productId": "%s",
                                  "quantityChange": 2.000,
                                  "referenceType": "TEST",
                                  "notes": "Security test"
                                }
                                """.formatted(productId)))
                .andExpect(status().isForbidden());

        verify(inventoryService, never()).adjust(any(), any());
    }

    @Test
    void adminCanAdjustStock() throws Exception {
        when(inventoryService.adjust(any(), eq("admin@example.com")))
                .thenReturn(inventoryResponse);

        mockMvc.perform(post("/api/v1/inventory/adjustments")
                        .with(user("admin@example.com").roles("ADMIN"))
                        .contentType("application/json")
                        .content("""
                                {
                                  "productId": "%s",
                                  "quantityChange": 2.000,
                                  "referenceType": "TEST",
                                  "notes": "Security test"
                                }
                                """.formatted(productId)))
                .andExpect(status().isOk());

        verify(inventoryService).adjust(any(), eq("admin@example.com"));
    }

    @Test
    void staffCanReadInventory() throws Exception {
        when(inventoryService.getInventory(productId))
                .thenReturn(inventoryResponse);

        mockMvc.perform(get("/api/v1/inventory/{productId}", productId)
                        .with(user("staff@example.com").roles("STAFF")))
                .andExpect(status().isOk());

        verify(inventoryService).getInventory(productId);
    }
}
