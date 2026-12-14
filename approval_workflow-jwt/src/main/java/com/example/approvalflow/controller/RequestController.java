package com.example.approvalflow.controller;

import com.example.approvalflow.common.ApiResponse;
import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.dto.UpdateRequestDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.security.UserPrincipal;
import com.example.approvalflow.service.RequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/requests")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Approval Requests", description = "JWT-authenticated approval workflow endpoints")
public class RequestController {

    private final RequestService requestService;

    public RequestController(RequestService requestService) {
        this.requestService = requestService;
    }

    @PostMapping
    @Operation(summary = "Create a new DRAFT approval request")
    public ResponseEntity<ApiResponse<RequestResponseDto>> create(
            @Valid @RequestBody CreateRequestDto dto,
            @AuthenticationPrincipal UserPrincipal principal) {
        ApprovalRequest saved = requestService.create(dto, principal.getId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Request created", requestService.toDto(saved)));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a DRAFT request (creator only)")
    public ApiResponse<RequestResponseDto> update(
            @PathVariable String id,
            @Valid @RequestBody UpdateRequestDto dto,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request updated",
                requestService.toDto(requestService.update(id, dto, principal.getId())));
    }

    @GetMapping
    @Operation(summary = "Search and paginate requests (USER sees own only; REVIEWER/ADMIN see all)")
    public ApiResponse<Page<RequestResponseDto>> findAll(
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) RequestPriority priority,
            @RequestParam(required = false) RequestCategory category,
            @RequestParam(required = false) String createdByUserId,
            @RequestParam(required = false) String assignedReviewerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal UserPrincipal principal) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<RequestResponseDto> result = requestService.findAll(
                status, priority, category, createdByUserId, assignedReviewerId, pageable, principal.getId())
                .map(requestService::toDto);
        return ApiResponse.success("Requests fetched", result);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a request by id")
    public ApiResponse<RequestResponseDto> findById(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request fetched",
                requestService.toDto(requestService.findById(id, principal.getId())));
    }

    @GetMapping("/by-user/{userId}")
    @Operation(summary = "Get requests created by a specific user")
    public ApiResponse<List<RequestResponseDto>> findByUser(
            @PathVariable String userId,
            @AuthenticationPrincipal UserPrincipal principal) {
        List<RequestResponseDto> result = requestService.findByUser(userId, principal.getId()).stream()
                .map(requestService::toDto).toList();
        return ApiResponse.success("User requests fetched", result);
    }

    @PostMapping("/{id}/submit")
    @Operation(summary = "Submit a DRAFT request for approval (creator only)")
    public ApiResponse<RequestResponseDto> submit(
            @PathVariable String id,
            @Valid @RequestBody(required = false) SubmitRequestDto dto,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request submitted",
                requestService.toDto(requestService.submit(id, dto, principal.getId())));
    }

    @PatchMapping("/{id}/assign/{reviewerId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Assign a reviewer to a request (ADMIN only)")
    public ApiResponse<RequestResponseDto> assign(
            @PathVariable String id,
            @PathVariable String reviewerId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Reviewer assigned",
                requestService.toDto(requestService.assign(id, reviewerId, principal.getId())));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('REVIEWER', 'ADMIN')")
    @Operation(summary = "Approve a PENDING or ESCALATED request (REVIEWER or ADMIN)")
    public ApiResponse<RequestResponseDto> approve(
            @PathVariable String id,
            @Valid @RequestBody(required = false) RequestDecisionDto dto,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request approved",
                requestService.toDto(requestService.approve(id, dto, principal.getId())));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('REVIEWER', 'ADMIN')")
    @Operation(summary = "Reject a PENDING or ESCALATED request (REVIEWER or ADMIN)")
    public ApiResponse<RequestResponseDto> reject(
            @PathVariable String id,
            @Valid @RequestBody(required = false) RequestDecisionDto dto,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request rejected",
                requestService.toDto(requestService.reject(id, dto, principal.getId())));
    }

    @PostMapping("/{id}/escalate")
    @PreAuthorize("hasAnyRole('REVIEWER', 'ADMIN')")
    @Operation(summary = "Escalate a PENDING request (REVIEWER or ADMIN)")
    public ApiResponse<RequestResponseDto> escalate(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request escalated",
                requestService.toDto(requestService.escalate(id, principal.getId())));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Close an APPROVED or REJECTED request (ADMIN only)")
    public ApiResponse<RequestResponseDto> close(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request closed",
                requestService.toDto(requestService.close(id, principal.getId())));
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Archive a CLOSED request (ADMIN only)")
    public ApiResponse<RequestResponseDto> archive(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request archived",
                requestService.toDto(requestService.archive(id, principal.getId())));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Soft delete a DRAFT request (creator or ADMIN)")
    public ApiResponse<RequestResponseDto> delete(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.success("Request deleted",
                requestService.toDto(requestService.delete(id, principal.getId())));
    }
}
