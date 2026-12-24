package com.hardwarestore.erp.auth.service;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private AppUserRepository repository;

    @InjectMocks
    private CustomUserDetailsService service;

    @Test
    void loadsActiveAdmin() {
        AppUser user = AppUser.createAdmin(
                "admin@example.com", "Test Admin", "bcrypt-hash"
        );
        when(repository.findByEmailIgnoreCase("ADMIN@example.com"))
                .thenReturn(Optional.of(user));

        UserDetails details = service.loadUserByUsername(" ADMIN@example.com ");

        assertTrue(details.isEnabled());
        assertTrue(details.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")));
    }

    @Test
    void marksInactiveUserAsDisabled() {
        AppUser user = AppUser.createAdmin(
                "admin@example.com", "Test Admin", "bcrypt-hash"
        );
        ReflectionTestUtils.setField(user, "active", false);

        when(repository.findByEmailIgnoreCase("admin@example.com"))
                .thenReturn(Optional.of(user));

        UserDetails details = service.loadUserByUsername("admin@example.com");

        assertFalse(details.isEnabled());
    }

    @Test
    void rejectsUnknownEmail() {
        when(repository.findByEmailIgnoreCase("missing@example.com"))
                .thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class,
                () -> service.loadUserByUsername("missing@example.com"));
    }
}
