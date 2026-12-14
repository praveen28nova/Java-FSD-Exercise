package com.example.approvalflow.security;

import com.example.approvalflow.enums.Role;
import com.example.approvalflow.model.User;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "test-secret-key-at-least-32-bytes-long-123456";

    @Test
    void generatesAndValidatesJwtForUser() {
        JwtService jwtService = new JwtService(SECRET, 3600_000L);
        User user = new User();
        user.setId("6744b0a1f1a2b3c4d5e6f004");
        user.setName("Asha Nair");
        user.setEmail("asha@approvalflow.test");
        user.setPasswordHash("hashed");
        user.setRole(Role.USER);
        user.setActive(true);

        String token = jwtService.generateToken(user);
        UserPrincipal principal = new UserPrincipal(user);

        assertThat(jwtService.extractEmail(token)).isEqualTo("asha@approvalflow.test");
        assertThat(jwtService.extractUserId(token)).isEqualTo("6744b0a1f1a2b3c4d5e6f004");
        assertThat(jwtService.isTokenValid(token, principal)).isTrue();
    }

    @Test
    void rejectsExpiredToken() {
        JwtService jwtService = new JwtService(SECRET, -1000L);
        User user = new User();
        user.setId("user-1");
        user.setName("Asha");
        user.setEmail("asha@approvalflow.test");
        user.setRole(Role.USER);

        String expiredToken = jwtService.generateToken(user);
        assertThatThrownBy(() -> jwtService.extractEmail(expiredToken))
                .isInstanceOf(JwtException.class);
    }
}
