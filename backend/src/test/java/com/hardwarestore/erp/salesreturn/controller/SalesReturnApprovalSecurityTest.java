package com.hardwarestore.erp.salesreturn.controller;

import com.hardwarestore.erp.auth.service.CustomUserDetailsService;
import com.hardwarestore.erp.config.RestAuthenticationEntryPoint;
import com.hardwarestore.erp.config.SecurityConfig;
import com.hardwarestore.erp.salesreturn.service.SalesReturnService;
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

@WebMvcTest(SalesReturnController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class})
class SalesReturnApprovalSecurityTest {

    private static final UUID RETURN_ID =
            UUID.fromString("55555555-5555-5555-5555-555555555555");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SalesReturnService salesReturnService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    @Test
    void anonymousUserCannotApproveSalesReturn() throws Exception {
        mockMvc.perform(post("/api/v1/sales-returns/{id}/approve", RETURN_ID))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(salesReturnService);
    }

    @Test
    void staffCannotApproveSalesReturn() throws Exception {
        mockMvc.perform(post("/api/v1/sales-returns/{id}/approve", RETURN_ID)
                        .with(user("staff").roles("STAFF")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(salesReturnService);
    }

    @Test
    void adminCanApproveSalesReturn() throws Exception {
        mockMvc.perform(post("/api/v1/sales-returns/{id}/approve", RETURN_ID)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        verify(salesReturnService).approve(eq(RETURN_ID), eq("admin"));
    }
}
