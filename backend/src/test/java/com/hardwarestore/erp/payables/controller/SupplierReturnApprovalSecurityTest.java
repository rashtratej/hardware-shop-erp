package com.hardwarestore.erp.payables.controller;

import com.hardwarestore.erp.auth.service.CustomUserDetailsService;
import com.hardwarestore.erp.config.RestAuthenticationEntryPoint;
import com.hardwarestore.erp.config.SecurityConfig;
import com.hardwarestore.erp.payables.service.SupplierReturnService;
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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SupplierReturnController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class})
class SupplierReturnApprovalSecurityTest {

    private static final UUID RETURN_ID =
            UUID.fromString("66666666-6666-6666-6666-666666666666");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SupplierReturnService supplierReturnService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @Test
    void anonymousUserCannotApproveSupplierReturn() throws Exception {
        mockMvc.perform(post("/api/v1/supplier-returns/{id}/approve", RETURN_ID))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(supplierReturnService);
    }

    @Test
    void staffCannotApproveSupplierReturn() throws Exception {
        mockMvc.perform(post("/api/v1/supplier-returns/{id}/approve", RETURN_ID)
                        .with(user("staff").roles("STAFF")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(supplierReturnService);
    }

    @Test
    void adminCanApproveSupplierReturn() throws Exception {
        mockMvc.perform(post("/api/v1/supplier-returns/{id}/approve", RETURN_ID)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        verify(supplierReturnService).approve(eq(RETURN_ID), eq("admin"));
    }
}
