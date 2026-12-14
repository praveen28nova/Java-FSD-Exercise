package com.example.approvalflow.dto;

public record AuthResponseDto(
        String accessToken,
        String tokenType,
        long expiresInMs,
        UserResponseDto user
) {}
