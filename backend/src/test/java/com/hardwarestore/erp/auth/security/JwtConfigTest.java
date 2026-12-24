package com.hardwarestore.erp.auth.security;

import com.hardwarestore.erp.auth.entity.AppUser;
import com.hardwarestore.erp.auth.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtConfigTest {

    private static final String SECRET =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String ISSUER = "hardware-shop-erp";

    @Test
    void generatedTokenContainsExpectedIdentityAndRole() {
        JwtConfig config = new JwtConfig();
        JwtEncoder encoder = config.jwtEncoder(config.jwtSecretKey(SECRET));
        JwtDecoder decoder = config.jwtDecoder(config.jwtSecretKey(SECRET), ISSUER);
        JwtService service = new JwtService(encoder, 900, ISSUER);

        AppUser user = AppUser.createAdmin(
                "admin@example.com", "Test Admin", "test-hash"
        );
        UUID id = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", id);

        Jwt decoded = decoder.decode(service.generateAccessToken(user));

        assertEquals(id.toString(), decoded.getSubject());
        assertEquals("ADMIN", decoded.getClaimAsString("role"));
        assertEquals(ISSUER, decoded.getClaimAsString("iss"));
    }

    @Test
    void decoderRejectsExpiredToken() {
        JwtConfig config = new JwtConfig();
        var key = config.jwtSecretKey(SECRET);
        JwtEncoder encoder = config.jwtEncoder(key);
        JwtDecoder decoder = config.jwtDecoder(key, ISSUER);

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(UUID.randomUUID().toString())
                .issuedAt(now.minusSeconds(120))
                .expiresAt(now.minusSeconds(60))
                .claim("role", "ADMIN")
                .build();

        String expiredToken = encoder.encode(
                JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).build(),
                        claims
                )
        ).getTokenValue();

        assertThrows(JwtException.class, () -> decoder.decode(expiredToken));
    }

    @Test
    void decoderRejectsDifferentIssuer() {
        JwtConfig config = new JwtConfig();
        JwtEncoder encoder = config.jwtEncoder(config.jwtSecretKey(SECRET));
        JwtDecoder decoder = config.jwtDecoder(
                config.jwtSecretKey(SECRET), "different-issuer"
        );
        JwtService service = new JwtService(encoder, 900, ISSUER);

        AppUser user = AppUser.createAdmin(
                "admin@example.com", "Test Admin", "test-hash"
        );
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());

        assertThrows(JwtException.class,
                () -> decoder.decode(service.generateAccessToken(user)));
    }

    @Test
    void rejectsShortSigningSecret() {
        JwtConfig config = new JwtConfig();

        assertThrows(IllegalStateException.class,
                () -> config.jwtSecretKey("too-short"));
    }
}
