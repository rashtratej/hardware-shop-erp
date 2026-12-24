package com.hardwarestore.erp.payables.controller;

import com.hardwarestore.erp.auth.service.CustomUserDetailsService;
import com.hardwarestore.erp.config.RestAuthenticationEntryPoint;
import com.hardwarestore.erp.config.SecurityConfig;
import com.hardwarestore.erp.payables.dto.SupplierCreditApplicationResponse;
import com.hardwarestore.erp.payables.dto.SupplierCreditBalanceResponse;
import com.hardwarestore.erp.payables.dto.SupplierCreditRefundResponse;
import com.hardwarestore.erp.payables.service.SupplierCreditSettlementService;
import com.hardwarestore.erp.config.PasswordConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SupplierCreditController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class})
class SupplierCreditControllerSecurityTest {

    private static final UUID CREDIT_ID =
            UUID.fromString("77777777-7777-7777-7777-777777777777");

    private static final UUID BILL_ID =
            UUID.fromString("88888888-8888-8888-8888-888888888888");

    private static final UUID APPLICATION_ID =
            UUID.fromString("99999999-9999-9999-9999-999999999999");

    private static final UUID REFUND_ID =
            UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SupplierCreditSettlementService service;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @Test
    void anonymousCannotReadCreditBalance() throws Exception {
        mockMvc.perform(get("/api/v1/supplier-credits/{creditId}/balance", CREDIT_ID))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    @Test
    void staffCanReadCreditBalance() throws Exception {
        when(service.getBalance(CREDIT_ID)).thenReturn(balanceResponse());

        mockMvc.perform(get("/api/v1/supplier-credits/{creditId}/balance", CREDIT_ID)
                        .with(user("staff").roles("STAFF")))
                .andExpect(status().isOk());

        verify(service).getBalance(CREDIT_ID);
    }

    @Test
    void adminCanReadApplicationsAndRefunds() throws Exception {
        when(service.getApplications(CREDIT_ID))
                .thenReturn(List.of(applicationResponse()));

        when(service.getRefunds(CREDIT_ID))
                .thenReturn(List.of(refundResponse()));

        mockMvc.perform(get(
                        "/api/v1/supplier-credits/{creditId}/applications",
                        CREDIT_ID
                ).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        mockMvc.perform(get(
                        "/api/v1/supplier-credits/{creditId}/refunds",
                        CREDIT_ID
                ).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        verify(service).getApplications(CREDIT_ID);
        verify(service).getRefunds(CREDIT_ID);
    }

    @Test
    void staffCannotApplyCredit() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/supplier-credits/{creditId}/applications",
                        CREDIT_ID
                )
                        .with(user("staff").roles("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applicationRequest()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void adminCanApplyCredit() throws Exception {
        when(service.applyCredit(
                eq(CREDIT_ID),
                any(),
                eq("admin")
        )).thenReturn(applicationResponse());

        mockMvc.perform(post(
                        "/api/v1/supplier-credits/{creditId}/applications",
                        CREDIT_ID
                )
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(applicationRequest()))
                .andExpect(status().isCreated());

        verify(service).applyCredit(
                eq(CREDIT_ID),
                any(),
                eq("admin")
        );
    }

    @Test
    void staffCannotRecordRefund() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/supplier-credits/{creditId}/refunds",
                        CREDIT_ID
                )
                        .with(user("staff").roles("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refundRequest()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void adminCanRecordRefund() throws Exception {
        when(service.refundCredit(
                eq(CREDIT_ID),
                any(),
                eq("admin")
        )).thenReturn(refundResponse());

        mockMvc.perform(post(
                        "/api/v1/supplier-credits/{creditId}/refunds",
                        CREDIT_ID
                )
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(refundRequest()))
                .andExpect(status().isCreated());

        verify(service).refundCredit(
                eq(CREDIT_ID),
                any(),
                eq("admin")
        );
    }

    private String applicationRequest() {
        return """
                {
                  "supplierBillId": "%s",
                  "amount": 100.00,
                  "idempotencyKey": "%s"
                }
                """.formatted(BILL_ID, UUID.randomUUID());
    }

    private String refundRequest() {
        return """
                {
                  "amount": 100.00,
                  "paymentMethod": "BANK_TRANSFER",
                  "paymentReference": "REFUND-TEST-001",
                  "refundedAt": "2026-12-01T10:00:00Z",
                  "note": "Test refund",
                  "idempotencyKey": "%s"
                }
                """.formatted(UUID.randomUUID());
    }

    private SupplierCreditBalanceResponse balanceResponse() {
        return new SupplierCreditBalanceResponse(
                CREDIT_ID,
                "SCN/2026-27/000001",
                UUID.randomUUID(),
                "Test Supplier",
                new BigDecimal("500.00"),
                new BigDecimal("100.00"),
                BigDecimal.ZERO,
                new BigDecimal("400.00")
        );
    }

    private SupplierCreditApplicationResponse applicationResponse() {
        return new SupplierCreditApplicationResponse(
                APPLICATION_ID,
                CREDIT_ID,
                "SCN/2026-27/000001",
                BILL_ID,
                "SUP-INV-001",
                new BigDecimal("100.00"),
                UUID.randomUUID(),
                Instant.parse("2026-12-01T10:00:00Z"),
                UUID.randomUUID()
        );
    }

    private SupplierCreditRefundResponse refundResponse() {
        return new SupplierCreditRefundResponse(
                REFUND_ID,
                CREDIT_ID,
                "SCN/2026-27/000001",
                new BigDecimal("100.00"),
                "BANK_TRANSFER",
                "REFUND-TEST-001",
                Instant.parse("2026-12-01T10:00:00Z"),
                "Test refund",
                UUID.randomUUID(),
                UUID.randomUUID()
        );
    }
}
