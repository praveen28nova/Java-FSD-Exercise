package com.example.approvalflow.controller;

import com.example.approvalflow.common.ApiResponse;
import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.service.RequestService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/requests")
public class RequestController {
    private final RequestService requestService;

    public RequestController(RequestService requestService) {
        this.requestService = requestService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<RequestResponseDto>> create(@Valid @RequestBody CreateRequestDto dto) {
        ApprovalRequest saved = requestService.create(dto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Request created", requestService.toDto(saved)));
    }

    @GetMapping
    public ApiResponse<Page<RequestResponseDto>> findAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<RequestResponseDto> result = requestService.findAll(pageable).map(requestService::toDto);
        return ApiResponse.success("Requests fetched", result);
    }

    @GetMapping("/{id}")
    public ApiResponse<RequestResponseDto> findById(@PathVariable String id) {
        return ApiResponse.success("Request fetched", requestService.toDto(requestService.findById(id)));
    }

    @GetMapping("/by-user/{userId}")
    public ApiResponse<List<RequestResponseDto>> findByUser(@PathVariable String userId) {
        List<RequestResponseDto> result = requestService.findByUser(userId).stream()
                .map(requestService::toDto).toList();
        return ApiResponse.success("User requests fetched", result);
    }

    @PostMapping("/{id}/submit")
    public ApiResponse<RequestResponseDto> submit(
            @PathVariable String id, @Valid @RequestBody SubmitRequestDto dto) {
        return ApiResponse.success("Request submitted",
                requestService.toDto(requestService.submit(id, dto)));
    }

    @PostMapping("/{id}/approve")
    public ApiResponse<RequestResponseDto> approve(
            @PathVariable String id, @Valid @RequestBody RequestDecisionDto dto) {
        return ApiResponse.success("Request approved",
                requestService.toDto(requestService.approve(id, dto)));
    }

    @PostMapping("/{id}/reject")
    public ApiResponse<RequestResponseDto> reject(
            @PathVariable String id, @Valid @RequestBody RequestDecisionDto dto) {
        return ApiResponse.success("Request rejected",
                requestService.toDto(requestService.reject(id, dto)));
    }

    @PostMapping("/{id}/escalate")
    public ApiResponse<RequestResponseDto> escalate(@PathVariable String id) {
        return ApiResponse.success("Request escalated",
                requestService.toDto(requestService.escalate(id)));
    }

    @PostMapping("/{id}/close")
    public ApiResponse<RequestResponseDto> close(@PathVariable String id) {
        return ApiResponse.success("Request closed",
                requestService.toDto(requestService.close(id)));
    }

    @PostMapping("/{id}/archive")
    public ApiResponse<RequestResponseDto> archive(@PathVariable String id) {
        return ApiResponse.success("Request archived",
                requestService.toDto(requestService.archive(id)));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<RequestResponseDto> delete(@PathVariable String id) {
        return ApiResponse.success("Request deleted",
                requestService.toDto(requestService.delete(id)));
    }
}
