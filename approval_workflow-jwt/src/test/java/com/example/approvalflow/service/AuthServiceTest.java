package com.example.approvalflow.service;

import com.example.approvalflow.dto.AuthResponseDto;
import com.example.approvalflow.dto.LoginRequestDto;
import com.example.approvalflow.dto.RegisterRequestDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.UserRepository;
import com.example.approvalflow.security.JwtService;
import com.example.approvalflow.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuthenticationManager authenticationManager;

    private PasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private UserService userService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtService = new JwtService("test-secret-key-at-least-32-bytes-long-123456", 3600_000L);
        userService = new UserService(userRepository, passwordEncoder);
        authService = new AuthService(userRepository, userService, passwordEncoder, authenticationManager, jwtService);
    }

    @Test
    void registerCreatesUserAndReturnsJwtToken() {
        RegisterRequestDto dto = new RegisterRequestDto("Asha Nair", " Asha@ApprovalFlow.Test ", "Password@123");
        when(userRepository.existsByEmailIgnoreCase("asha@approvalflow.test")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("6744b0a1f1a2b3c4d5e6f004");
            return u;
        });

        AuthResponseDto response = authService.register(dto);

        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.user().id()).isEqualTo("6744b0a1f1a2b3c4d5e6f004");
        assertThat(response.user().email()).isEqualTo("asha@approvalflow.test");
        assertThat(response.user().role()).isEqualTo(Role.USER);
        assertThat(jwtService.extractEmail(response.accessToken())).isEqualTo("asha@approvalflow.test");
    }

    @Test
    void registerRejectsDuplicateEmail() {
        RegisterRequestDto dto = new RegisterRequestDto("Asha", "asha@approvalflow.test", "Password@123");
        when(userRepository.existsByEmailIgnoreCase("asha@approvalflow.test")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(dto))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void loginUpdatesLastLoginAtAndReturnsJwt() {
        User user = new User();
        user.setId("6744b0a1f1a2b3c4d5e6f001");
        user.setName("Priya Sharma");
        user.setEmail("admin@approvalflow.test");
        user.setPasswordHash(passwordEncoder.encode("Password@123"));
        user.setRole(Role.ADMIN);
        user.setActive(true);

        Authentication auth = new UsernamePasswordAuthenticationToken(
                new UserPrincipal(user), null, new UserPrincipal(user).getAuthorities());
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponseDto response = authService.login(new LoginRequestDto("admin@approvalflow.test", "Password@123"));

        assertThat(response.user().role()).isEqualTo(Role.ADMIN);
        assertThat(user.getLastLoginAt()).isNotNull();
        assertThat(jwtService.extractUserId(response.accessToken())).isEqualTo("6744b0a1f1a2b3c4d5e6f001");
    }
}
