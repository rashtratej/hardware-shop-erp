package com.hardwarestore.erp.payment.controller;

import com.hardwarestore.erp.auth.service.CustomUserDetailsService;
import com.hardwarestore.erp.config.RestAuthenticationEntryPoint;
import com.hardwarestore.erp.config.SecurityConfig;
import com.hardwarestore.erp.payment.service.CustomerPaymentService;
import com.hardwarestore.erp.payment.service.PaymentAllocationService;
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

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CustomerPaymentController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class})
class CustomerPaymentAllocationSecurityTest {

    private static final UUID PAYMENT_ID =
            UUID.fromString("33333333-3333-3333-3333-333333333333");

    private static final UUID INVOICE_ID =
            UUID.fromString("44444444-4444-4444-4444-444444444444");

    private static final String REQUEST_JSON = """
            {
              "allocations": [
                {
                  "invoiceId": "44444444-4444-4444-4444-444444444444",
                  "amount": 50.00
                }
              ]
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerPaymentService customerPaymentService;

    @MockitoBean
    private PaymentAllocationService allocationService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @Test
    void anonymousUserCannotAllocateCustomerReceipt() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/customer-receipts/{paymentId}/allocations",
                        PAYMENT_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_JSON))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(allocationService);
    }

    @Test
    void staffCannotAllocateCustomerReceipt() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/customer-receipts/{paymentId}/allocations",
                        PAYMENT_ID)
                        .with(user("staff").roles("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_JSON))
                .andExpect(status().isForbidden());

        verifyNoInteractions(allocationService);
    }

    @Test
    void adminCanAllocateCustomerReceipt() throws Exception {
        mockMvc.perform(post(
                        "/api/v1/customer-receipts/{paymentId}/allocations",
                        PAYMENT_ID)
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST_JSON))
                .andExpect(status().isCreated());

        verify(allocationService).allocate(
                eq(PAYMENT_ID),
                any(com.hardwarestore.erp.payment.dto.PaymentAllocationRequest.class));
    }
}
