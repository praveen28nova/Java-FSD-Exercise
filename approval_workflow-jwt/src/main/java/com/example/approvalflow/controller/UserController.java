package com.example.approvalflow.controller;

import com.example.approvalflow.common.ApiResponse;
import com.example.approvalflow.dto.CreateUserRequest;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Users", description = "User management (JWT protected)")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER')")
    @Operation(summary = "List all users (ADMIN or REVIEWER)")
    public ApiResponse<List<UserResponseDto>> findAll() {
        return ApiResponse.success("Users fetched", userService.findAll());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'REVIEWER') or #id == authentication.principal.id")
    @Operation(summary = "Get a user by id (ADMIN, REVIEWER, or own profile)")
    public ApiResponse<UserResponseDto> findById(@PathVariable String id) {
        return ApiResponse.success("User fetched", userService.findById(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a user with any role (ADMIN only)")
    public ApiResponse<UserResponseDto> createUser(
            @Valid @RequestBody CreateUserRequest request) {
        return ApiResponse.success("User created successfully",
                userService.createUser(request));
    }

    @PatchMapping("/{id}/active")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Activate or deactivate a user (ADMIN only)")
    public ApiResponse<UserResponseDto> setActive(
            @PathVariable String id,
            @RequestBody Map<String, Boolean> body) {

        Boolean active = body.get("active");
        if (active == null) {
            throw new BadRequestException("active is required");
        }

        return ApiResponse.success("User active state updated",
                userService.setActive(id, active));
    }

    @PatchMapping("/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a user's role (ADMIN only)")
    public ApiResponse<UserResponseDto> updateRole(
            @PathVariable String id,
            @RequestBody Map<String, Role> body) {

        Role role = body.get("role");
        if (role == null) {
            throw new BadRequestException("role is required");
        }

        return ApiResponse.success("User role updated",
                userService.updateRole(id, role));
    }
}
