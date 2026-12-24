package com.hardwarestore.erp.payables.controller;

import com.hardwarestore.erp.auth.service.CustomUserDetailsService;
import com.hardwarestore.erp.config.RestAuthenticationEntryPoint;
import com.hardwarestore.erp.config.SecurityConfig;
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

import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SupplierBillController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class})
class SupplierBillIssueSecurityTest {

    private static final UUID BILL_ID =
            UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SupplierBillService supplierBillService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @Test
    void anonymousUserCannotIssueSupplierBill() throws Exception {
        mockMvc.perform(post("/api/v1/supplier-bills/{billId}/issue", BILL_ID))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(supplierBillService);
    }

    @Test
    void staffCannotIssueSupplierBill() throws Exception {
        mockMvc.perform(post("/api/v1/supplier-bills/{billId}/issue", BILL_ID)
                        .with(user("staff").roles("STAFF")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(supplierBillService);
    }

    @Test
    void adminCanIssueSupplierBill() throws Exception {
        mockMvc.perform(post("/api/v1/supplier-bills/{billId}/issue", BILL_ID)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        verify(supplierBillService).issue(BILL_ID);
    }
}
