package com.example.approvalflow.service;

import com.example.approvalflow.dto.AuthResponseDto;
import com.example.approvalflow.dto.LoginRequestDto;
import com.example.approvalflow.dto.RegisterRequestDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.UserRepository;
import com.example.approvalflow.security.JwtService;
import com.example.approvalflow.security.UserPrincipal;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            UserService userService,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    public AuthResponseDto register(RegisterRequestDto dto) {
        String normalizedEmail = dto.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BadRequestException("Email already registered");
        }

        Instant now = Instant.now();
        User user = new User();
        user.setName(dto.name().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(dto.password()));
        user.setRole(Role.USER);
        user.setActive(true);
        user.setActiveRequestCount(0);
        user.setLastLoginAt(now);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        user.setVersion(0);

        User saved = userRepository.save(user);
        return buildAuthResponse(saved);
    }

    public AuthResponseDto login(LoginRequestDto dto) {
        String normalizedEmail = dto.email().trim().toLowerCase(Locale.ROOT);
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, dto.password()));

        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user = principal.getUser();
        Instant now = Instant.now();
        user.setLastLoginAt(now);
        user.setUpdatedAt(now);
        User saved = userRepository.save(user);

        return buildAuthResponse(saved);
    }

    public UserResponseDto currentUser(UserPrincipal principal) {
        return userService.toDto(userService.findUser(principal.getId()));
    }

    private AuthResponseDto buildAuthResponse(User user) {
        String token = jwtService.generateToken(user);
        return new AuthResponseDto(
                token,
                "Bearer",
                jwtService.getExpirationMs(),
                userService.toDto(user)
        );
    }
}
