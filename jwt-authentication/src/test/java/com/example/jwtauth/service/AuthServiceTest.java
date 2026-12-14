package com.example.jwtauth.service;

import com.example.jwtauth.dto.auth.AuthResponse;
import com.example.jwtauth.dto.auth.LoginRequest;
import com.example.jwtauth.dto.auth.RegisterRequest;
import com.example.jwtauth.model.User;
import com.example.jwtauth.model.enums.Role;
import com.example.jwtauth.repository.UserRepository;
import com.example.jwtauth.security.CustomUserDetailsService;
import com.example.jwtauth.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Base64;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuthenticationManager authenticationManager;

    private PasswordEncoder passwordEncoder;
    private CustomUserDetailsService userDetailsService;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        userDetailsService = new CustomUserDetailsService(userRepository);
        String secret = Base64.getEncoder()
                .encodeToString("my-test-secret-key-at-least-32-bytes!".getBytes());
        jwtService = new JwtService(secret, 900_000L, 604_800_000L);
        authService = new AuthService(userRepository, passwordEncoder, authenticationManager, userDetailsService, jwtService);
    }

    @Test
    void registerNormalizesEmailHashesPasswordAssignsUserRoleAndReturnsTokens() {
        when(userRepository.existsByEmail("john@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDetails loaded = org.springframework.security.core.userdetails.User
                .withUsername("john@example.com")
                .password("hashed")
                .authorities("ROLE_USER")
                .build();
        User stored = new User("John", "john@example.com", passwordEncoder.encode("John@12345"), Set.of(Role.USER));
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(stored));

        AuthResponse response = authService.register(new RegisterRequest(" John ", "JOHN@example.com ", "John@12345"));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertEquals("John", saved.getName());
        assertEquals("john@example.com", saved.getEmail());
        assertEquals(Set.of(Role.USER), saved.getRoles());
        assertTrue(passwordEncoder.matches("John@12345", saved.getPassword()));

        assertEquals("Bearer", response.tokenType());
        assertTrue(jwtService.isValid(response.accessToken(), loaded, "ACCESS"));
        assertTrue(jwtService.isValid(response.refreshToken(), loaded, "REFRESH"));
    }

    @Test
    void registerDuplicateEmailThrowsConflict() {
        when(userRepository.existsByEmail("john@example.com")).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> authService.register(new RegisterRequest("John", "john@example.com", "John@12345")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void loginAuthenticatesAndReturnsTokens() {
        User stored = new User("John", "john@example.com", passwordEncoder.encode("John@12345"), Set.of(Role.USER));
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(stored));

        AuthResponse response = authService.login(new LoginRequest("john@example.com", "John@12345"));

        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
        assertNotNull(response.accessToken());
        assertNotNull(response.refreshToken());
    }

    @Test
    void refreshRejectsAccessTokenWith401() {
        User stored = new User("John", "john@example.com", passwordEncoder.encode("John@12345"), Set.of(Role.USER));
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(stored));
        UserDetails details = userDetailsService.loadUserByUsername("john@example.com");
        String accessToken = jwtService.generateAccessToken(details);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> authService.refresh(accessToken));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
    }

    @Test
    void refreshIssuesNewTokensForValidRefreshToken() {
        User stored = new User("John", "john@example.com", passwordEncoder.encode("John@12345"), Set.of(Role.USER));
        when(userRepository.findByEmail("john@example.com")).thenReturn(Optional.of(stored));
        UserDetails details = userDetailsService.loadUserByUsername("john@example.com");
        String refreshToken = jwtService.generateRefreshToken(details);

        AuthResponse refreshed = authService.refresh(refreshToken);
        assertTrue(jwtService.isValid(refreshed.accessToken(), details, "ACCESS"));
        assertTrue(jwtService.isValid(refreshed.refreshToken(), details, "REFRESH"));
    }
}
