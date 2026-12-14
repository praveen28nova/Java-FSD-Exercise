package com.example.approvalflow.dto;

import jakarta.validation.constraints.Size;

public record RequestDecisionDto(
        @Size(max = 1000) String reason
) {}
