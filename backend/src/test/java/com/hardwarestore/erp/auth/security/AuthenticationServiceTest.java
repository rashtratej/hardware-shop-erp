package com.hardwarestore.erp.auth.security;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import com.hardwarestore.erp.auth.service.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private AppUserRepository repository;

    @Mock
    private JwtService jwtService;

    @InjectMocks
    private AuthenticationService service;

    @Test
    void successfulLoginReturnsTokenAndUserDetails() {
        UUID id = UUID.randomUUID();
        AppUser user = AppUser.createAdmin(
                "admin@example.com", "Test Admin", "bcrypt-hash"
        );
        ReflectionTestUtils.setField(user, "id", id);

        Authentication authenticated = new UsernamePasswordAuthenticationToken(
                "admin@example.com", null, List.of()
        );

        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authenticated);
        when(repository.findByEmailIgnoreCase("admin@example.com"))
                .thenReturn(Optional.of(user));
        when(jwtService.generateAccessToken(user))
                .thenReturn("signed-test-token");

        AuthenticationService.LoginResult result =
                service.login(" admin@example.com ", "correct-password");

        assertEquals("signed-test-token", result.accessToken());
        assertEquals(id.toString(), result.userId());
        assertEquals("admin@example.com", result.email());
        assertEquals("ADMIN", result.role());
    }

    @Test
    void invalidCredentialsDoNotIssueToken() {
        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Invalid credentials"));

        assertThrows(BadCredentialsException.class,
                () -> service.login("admin@example.com", "wrong-password"));

        verify(repository, never()).findByEmailIgnoreCase(any());
        verify(jwtService, never()).generateAccessToken(any());
    }
}
