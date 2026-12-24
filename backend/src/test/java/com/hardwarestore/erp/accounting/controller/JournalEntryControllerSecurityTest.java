package com.hardwarestore.erp.accounting.controller;

import tools.jackson.databind.ObjectMapper;
import com.hardwarestore.erp.accounting.dto.JournalEntryResponse;
import com.hardwarestore.erp.accounting.dto.ReverseJournalRequest;
import com.hardwarestore.erp.accounting.service.JournalEntryService;
import com.hardwarestore.erp.auth.service.CustomUserDetailsService;
import com.hardwarestore.erp.config.RestAuthenticationEntryPoint;
import com.hardwarestore.erp.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(JournalEntryController.class)
@AutoConfigureMockMvc(addFilters = true)
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class})
class JournalEntryControllerSecurityTest {

    private static final UUID JOURNAL_ID =
            UUID.fromString("77efda01-3b6e-4a46-8b3f-2b41f104d4bd");

    private static final UUID ADMIN_ID =
            UUID.fromString("ef6bd9b0-9ede-44ba-a054-3de19b7a8c2b");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private JournalEntryService journalEntryService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    @MockitoBean
    private PasswordEncoder passwordEncoder;

    private JournalEntryResponse response() {
        return new JournalEntryResponse(
                JOURNAL_ID,
                "JV/2027-28/SECURITY-TEST",
                LocalDate.of(2027, 4, 1),
                "Security test journal",
                "POSTED",
                UUID.fromString("34c2a8bd-fc2f-475f-a1d0-14111b866fa4"),
                "TEST-PERIOD-2027",
                null,
                null,
                null,
                ADMIN_ID,
                "Admin",
                ADMIN_ID,
                "Admin",
                Instant.parse("2027-04-01T10:00:00Z"),
                Instant.parse("2027-04-01T10:05:00Z"),
                new BigDecimal("100.00"),
                new BigDecimal("100.00"),
                List.of()
        );
    }

    @Test
    void anonymousUserCannotReverseJournal() throws Exception {
        mockMvc.perform(post("/api/v1/accounting/journals/{id}/reverse", JOURNAL_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReverseJournalRequest(
                                        LocalDate.of(2027, 4, 4),
                                        "Security test reversal"
                                )
                        )))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(journalEntryService);
    }

    @Test
    void staffCannotReverseJournal() throws Exception {
        mockMvc.perform(post("/api/v1/accounting/journals/{id}/reverse", JOURNAL_ID)
                        .with(user("staff").roles("STAFF"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReverseJournalRequest(
                                        LocalDate.of(2027, 4, 4),
                                        "Security test reversal"
                                )
                        )))
                .andExpect(status().isForbidden());

        verifyNoInteractions(journalEntryService);
    }

    @Test
    void adminCanReverseJournal() throws Exception {
        ReverseJournalRequest request = new ReverseJournalRequest(
                LocalDate.of(2027, 4, 4),
                "Security test reversal"
        );

        when(journalEntryService.reverse(
                eq(JOURNAL_ID),
                any(ReverseJournalRequest.class),
                eq(ADMIN_ID)
        )).thenReturn(response());

        mockMvc.perform(post("/api/v1/accounting/journals/{id}/reverse", JOURNAL_ID)
                        .with(user(ADMIN_ID.toString()).roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        verify(journalEntryService).reverse(
                eq(JOURNAL_ID),
                any(ReverseJournalRequest.class),
                eq(ADMIN_ID)
        );
    }

    @Test
    void anonymousUserCannotPostJournal() throws Exception {
        mockMvc.perform(post("/api/v1/accounting/journals/{id}/post", JOURNAL_ID))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(journalEntryService);
    }

    @Test
    void staffCannotPostJournal() throws Exception {
        mockMvc.perform(post("/api/v1/accounting/journals/{id}/post", JOURNAL_ID)
                        .with(user("staff").roles("STAFF")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(journalEntryService);
    }

    @Test
    void adminCanPostJournal() throws Exception {
        when(journalEntryService.post(JOURNAL_ID, ADMIN_ID))
                .thenReturn(response());

        mockMvc.perform(post("/api/v1/accounting/journals/{id}/post", JOURNAL_ID)
                        .with(user(ADMIN_ID.toString()).roles("ADMIN")))
                .andExpect(status().isOk());

        verify(journalEntryService).post(JOURNAL_ID, ADMIN_ID);
    }

    private Jwt bearerJwt(String role) {
        Instant now = Instant.now();

        return Jwt.withTokenValue("mock-" + role.toLowerCase() + "-token")
                .header("alg", "HS256")
                .subject(ADMIN_ID.toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("role", role)
                .build();
    }

    @Test
    void staffBearerTokenCannotReverseJournal() throws Exception {
        when(jwtDecoder.decode("mock-staff-token"))
                .thenReturn(bearerJwt("STAFF"));

        mockMvc.perform(post("/api/v1/accounting/journals/{id}/reverse", JOURNAL_ID)
                        .header("Authorization", "Bearer mock-staff-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReverseJournalRequest(
                                        LocalDate.of(2027, 4, 4),
                                        "Bearer security test"
                                )
                        )))
                .andExpect(status().isForbidden());

        verifyNoInteractions(journalEntryService);
    }

    @Test
    void adminBearerTokenCanReverseJournal() throws Exception {
        when(jwtDecoder.decode("mock-admin-token"))
                .thenReturn(bearerJwt("ADMIN"));

        when(journalEntryService.reverse(
                eq(JOURNAL_ID),
                any(ReverseJournalRequest.class),
                eq(ADMIN_ID)
        )).thenReturn(response());

        mockMvc.perform(post("/api/v1/accounting/journals/{id}/reverse", JOURNAL_ID)
                        .header("Authorization", "Bearer mock-admin-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReverseJournalRequest(
                                        LocalDate.of(2027, 4, 4),
                                        "Bearer security test"
                                )
                        )))
                .andExpect(status().isCreated());

        verify(journalEntryService).reverse(
                eq(JOURNAL_ID),
                any(ReverseJournalRequest.class),
                eq(ADMIN_ID)
        );
    }

}
