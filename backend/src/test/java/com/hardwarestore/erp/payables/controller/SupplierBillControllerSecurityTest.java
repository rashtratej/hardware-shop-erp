package com.hardwarestore.erp.payables.controller;

import com.hardwarestore.erp.auth.service.CustomUserDetailsService;
import com.hardwarestore.erp.config.RestAuthenticationEntryPoint;
import com.hardwarestore.erp.config.SecurityConfig;
import com.hardwarestore.erp.payables.dto.SupplierBillBalanceResponse;
import com.hardwarestore.erp.payables.dto.SupplierBillPaymentRequest;
import com.hardwarestore.erp.payables.dto.SupplierBillPaymentResponse;
import com.hardwarestore.erp.payables.dto.SupplierBillResponse;
import com.hardwarestore.erp.payables.service.SupplierBillPaymentService;
import com.hardwarestore.erp.payables.service.SupplierBillService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        SupplierBillController.class,
        SupplierBillPaymentController.class
})
@AutoConfigureMockMvc(addFilters = true)
@Import({
        SecurityConfig.class,
        RestAuthenticationEntryPoint.class
})
class SupplierBillControllerSecurityTest {

    private static final UUID BILL_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    private static final UUID SUPPLIER_ID =
            UUID.fromString("22222222-2222-2222-2222-222222222222");

    private static final UUID PAYMENT_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SupplierBillService supplierBillService;

    @MockitoBean
    private SupplierBillPaymentService supplierBillPaymentService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    private SupplierBillResponse billResponse() {
        return new SupplierBillResponse(
                BILL_ID,
                SUPPLIER_ID,
                "Test Supplier",
                "SUP-INV-001",
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 12, 1),
                "DRAFT",
                new BigDecimal("100.00"),
                new BigDecimal("18.00"),
                new BigDecimal("118.00")
        );
    }

    private SupplierBillPaymentResponse paymentResponse() {
        return new SupplierBillPaymentResponse(
                PAYMENT_ID,
                BILL_ID,
                "SUP-INV-001",
                new BigDecimal("50.00"),
                "BANK_TRANSFER",
                "TEST-REF-001",
                Instant.parse("2026-11-27T10:00:00Z"),
                UUID.randomUUID()
        );
    }

    private SupplierBillBalanceResponse balanceResponse() {
        return new SupplierBillBalanceResponse(
                BILL_ID,
                SUPPLIER_ID,
                "Test Supplier",
                "SUP-INV-001",
                LocalDate.of(2026, 11, 1),
                LocalDate.of(2026, 12, 1),
                "ISSUED",
                "PARTIALLY_PAID",
                new BigDecimal("118.00"),
                new BigDecimal("50.00"),
                BigDecimal.ZERO,
                new BigDecimal("68.00")
        );
    }

    @Test
    void staffCannotVoidSupplierBill() throws Exception {
        mockMvc.perform(post("/api/v1/supplier-bills/{billId}/void", BILL_ID)
                        .with(user("staff").roles("STAFF")))
                .andExpect(status().isForbidden());

        verify(supplierBillService, never()).voidDraft(any(UUID.class));
    }

    @Test
    void adminCanVoidSupplierBill() throws Exception {
        when(supplierBillService.voidDraft(BILL_ID))
                .thenReturn(billResponse());

        mockMvc.perform(post("/api/v1/supplier-bills/{billId}/void", BILL_ID)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        verify(supplierBillService).voidDraft(BILL_ID);
    }

    @Test
    void staffCannotRecordSupplierBillPayment() throws Exception {
        String requestJson = """
                {
                  "amount": 50.00,
                  "paymentMethod": "BANK_TRANSFER",
                  "paymentReference": "TEST-REF-001",
                  "paidAt": "2026-11-27T10:00:00Z"
                }
                """;

        mockMvc.perform(post(
                        "/api/v1/supplier-bills/{billId}/payments",
                        BILL_ID)
                        .with(user("staff").roles("STAFF"))
                        .contentType("application/json")
                        .content(requestJson))
                .andExpect(status().isForbidden());

        verify(supplierBillPaymentService, never())
                .recordPayment(
                        any(UUID.class),
                        any(SupplierBillPaymentRequest.class),
                        any(String.class));
    }

    @Test
    void adminCanRecordSupplierBillPayment() throws Exception {
        String requestJson = """
                {
                  "amount": 50.00,
                  "paymentMethod": "BANK_TRANSFER",
                  "paymentReference": "TEST-REF-001",
                  "paidAt": "2026-11-27T10:00:00Z"
                }
                """;

        when(supplierBillPaymentService.recordPayment(
                eq(BILL_ID),
                any(SupplierBillPaymentRequest.class),
                eq("admin")))
                .thenReturn(paymentResponse());

        mockMvc.perform(post(
                        "/api/v1/supplier-bills/{billId}/payments",
                        BILL_ID)
                        .with(user("admin").roles("ADMIN"))
                        .contentType("application/json")
                        .content(requestJson))
                .andExpect(status().isCreated());

        verify(supplierBillPaymentService).recordPayment(
                eq(BILL_ID),
                any(SupplierBillPaymentRequest.class),
                eq("admin"));
    }

    @Test
    void staffCanReadSupplierBillPaymentHistory() throws Exception {
        when(supplierBillPaymentService.getPayments(BILL_ID))
                .thenReturn(List.of());

        mockMvc.perform(get(
                        "/api/v1/supplier-bills/{billId}/payments",
                        BILL_ID)
                        .with(user("staff").roles("STAFF")))
                .andExpect(status().isOk());

        verify(supplierBillPaymentService).getPayments(BILL_ID);
    }

    @Test
    void staffCanReadSupplierBillBalance() throws Exception {
        when(supplierBillPaymentService.getBalance(BILL_ID))
                .thenReturn(balanceResponse());

        mockMvc.perform(get(
                        "/api/v1/supplier-bills/{billId}/balance",
                        BILL_ID)
                        .with(user("staff").roles("STAFF")))
                .andExpect(status().isOk());

        verify(supplierBillPaymentService).getBalance(BILL_ID);
    }

    @Test
    void anonymousUserCannotAccessSupplierBillPayments() throws Exception {
        mockMvc.perform(get(
                        "/api/v1/supplier-bills/{billId}/payments",
                        BILL_ID))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(supplierBillPaymentService);
    }
}