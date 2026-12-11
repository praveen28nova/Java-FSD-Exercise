package com.example.approvalflow.dto;

import jakarta.validation.constraints.NotBlank;

public record SubmitRequestDto(@NotBlank String reviewerUserId) {}
