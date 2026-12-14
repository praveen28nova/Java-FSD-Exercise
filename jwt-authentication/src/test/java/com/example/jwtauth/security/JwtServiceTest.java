package com.example.jwtauth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final String SECRET = Base64.getEncoder()
            .encodeToString("my-test-secret-key-at-least-32-bytes!".getBytes());

    @Test
    void generatesAndValidatesAccessAndRefreshTokens() {
        JwtService jwtService = new JwtService(SECRET, 900_000L, 604_800_000L);
        UserDetails user = User.withUsername("john@example.com")
                .password("encoded")
                .authorities("ROLE_USER")
                .build();

        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);

        assertEquals("john@example.com", jwtService.extractUsername(accessToken));
        assertTrue(jwtService.isValid(accessToken, user, "ACCESS"));
        assertFalse(jwtService.isValid(accessToken, user, "REFRESH"));

        assertTrue(jwtService.isValid(refreshToken, user, "REFRESH"));
        assertFalse(jwtService.isValid(refreshToken, user, "ACCESS"));

        Claims claims = jwtService.parse(accessToken);
        assertEquals("ACCESS", claims.get("type", String.class));
        assertEquals(900L, jwtService.getAccessExpirationSeconds());
    }

    @Test
    void rejectsExpiredToken() {
        JwtService jwtService = new JwtService(SECRET, -1000L, -1000L);
        UserDetails user = User.withUsername("john@example.com")
                .password("encoded")
                .authorities("ROLE_USER")
                .build();

        String expired = jwtService.generateAccessToken(user);
        assertThrows(JwtException.class, () -> jwtService.parse(expired));
    }
}
