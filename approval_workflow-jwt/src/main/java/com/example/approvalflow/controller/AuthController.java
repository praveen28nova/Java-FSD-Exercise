package com.example.approvalflow.controller;

import com.example.approvalflow.common.ApiResponse;
import com.example.approvalflow.dto.AuthResponseDto;
import com.example.approvalflow.dto.LoginRequestDto;
import com.example.approvalflow.dto.RegisterRequestDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.security.UserPrincipal;
import com.example.approvalflow.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Register, login, and inspect the authenticated user")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @Operation(summary = "Register a new USER account and return a JWT token")
    public ResponseEntity<ApiResponse<AuthResponseDto>> register(@Valid @RequestBody RegisterRequestDto request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("User registered successfully", authService.register(request)));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with email and password to obtain a JWT token")
    public ApiResponse<AuthResponseDto> login(@Valid @RequestBody LoginRequestDto request) {
        return ApiResponse.success("Login successful", authService.login(request));
    }

    @GetMapping("/me")
    @Operation(summary = "Get the currently authenticated user profile",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ApiResponse<UserResponseDto> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Authenticated user fetched", authService.currentUser(principal));
    }
}
