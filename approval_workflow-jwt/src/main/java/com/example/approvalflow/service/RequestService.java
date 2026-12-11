package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class RequestService {
    private final RequestRepository requestRepository;
    private final UserService userService;
    private final RequestNumberService requestNumberService;

    public RequestService(RequestRepository requestRepository, UserService userService,
                          RequestNumberService requestNumberService) {
        this.requestRepository = requestRepository;
        this.userService = userService;
        this.requestNumberService = requestNumberService;
    }

    public ApprovalRequest create(CreateRequestDto dto) {
        User creator = userService.findUser(dto.createdByUserId());
        if (!creator.isActive()) {
            throw new BadRequestException("Creator is inactive");
        }

        Instant now = Instant.now();
        ApprovalRequest request = new ApprovalRequest();
        request.setRequestNo(requestNumberService.next());
        request.setTitle(dto.title());
        request.setDescription(dto.description());
        request.setCategory(dto.category());
        request.setPriority(dto.priority());
        request.setStatus(RequestStatus.DRAFT);
        request.setCreatedBy(new ApprovalRequest.UserSnapshot(creator.getId(), creator.getName()));
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(0);
        request.setHistory(List.of(history("CREATED", null, RequestStatus.DRAFT, creator, "Request created")));
        return requestRepository.save(request);
    }

    public Page<ApprovalRequest> findAll(Pageable pageable) {
        return requestRepository.findByDeletedFalse(pageable);
    }

    public ApprovalRequest findById(String id) {
        ApprovalRequest request = requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));
        if (request.isDeleted()) {
            throw new ResourceNotFoundException("Request not found");
        }
        return request;
    }

    public List<ApprovalRequest> findByUser(String userId) {
        userService.findUser(userId);
        return requestRepository.findByCreatedByUserIdAndDeletedFalse(userId);
    }

    public ApprovalRequest submit(String id, SubmitRequestDto dto) {
        ApprovalRequest request = findById(id);
        requireStatus(request, RequestStatus.DRAFT);

        User reviewer = userService.findUser(dto.reviewerUserId());
        if (!reviewer.isActive() || (reviewer.getRole() != Role.REVIEWER && reviewer.getRole() != Role.ADMIN)) {
            throw new BadRequestException("Reviewer must be an active REVIEWER or ADMIN");
        }

        Instant now = Instant.now();
        RequestStatus previous = request.getStatus();
        request.setStatus(RequestStatus.PENDING);
        request.setSubmittedAt(now);
        request.setAssignedReviewer(new ApprovalRequest.UserSnapshot(reviewer.getId(), reviewer.getName()));
        ApprovalRequest.SlaInfo sla = new ApprovalRequest.SlaInfo();
        sla.setDueAt(now.plus(5, ChronoUnit.DAYS));
        sla.setBreached(false);
        request.setSla(sla);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(history("SUBMITTED", previous, RequestStatus.PENDING, reviewer, "Request submitted"));
        return requestRepository.save(request);
    }

    public ApprovalRequest approve(String id, RequestDecisionDto dto) {
        return decide(id, dto, "APPROVED");
    }

    public ApprovalRequest reject(String id, RequestDecisionDto dto) {
        return decide(id, dto, "REJECTED");
    }

    private ApprovalRequest decide(String id, RequestDecisionDto dto, String outcome) {
        ApprovalRequest request = findById(id);
        if (request.getStatus() != RequestStatus.PENDING
                && request.getStatus() != RequestStatus.ESCALATED) {
            throw new BadRequestException("Only PENDING or ESCALATED requests can be decided");
        }

        User reviewer = userService.findUser(dto.reviewerUserId());
        if (!reviewer.isActive() || (reviewer.getRole() != Role.REVIEWER && reviewer.getRole() != Role.ADMIN)) {
            throw new BadRequestException("Reviewer must be an active REVIEWER or ADMIN");
        }

        Instant now = Instant.now();
        RequestStatus previous = request.getStatus();
        RequestStatus target = "APPROVED".equals(outcome) ? RequestStatus.APPROVED : RequestStatus.REJECTED;
        request.setStatus(target);
        ApprovalRequest.Decision decision = new ApprovalRequest.Decision();
        decision.setOutcome(outcome);
        decision.setBy(new ApprovalRequest.DecisionActor(reviewer.getId(), reviewer.getName(), reviewer.getRole().name()));
        decision.setReason(dto.reason());
        decision.setAt(now);
        request.setDecision(decision);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(history(outcome, previous, target, reviewer, dto.reason()));
        return requestRepository.save(request);
    }

    public ApprovalRequest escalate(String id) {
        ApprovalRequest request = findById(id);
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new BadRequestException("Only PENDING requests can be escalated");
        }
        Instant now = Instant.now();
        RequestStatus previous = request.getStatus();
        request.setStatus(RequestStatus.ESCALATED);
        request.setEscalatedAt(now);
        if (request.getSla() != null) {
            request.getSla().setBreached(true);
            request.getSla().setBreachedAt(now);
        }
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(history("ESCALATED", previous, RequestStatus.ESCALATED, null, "SLA breached"));
        return requestRepository.save(request);
    }

    public ApprovalRequest close(String id) {
        ApprovalRequest request = findById(id);
        requireStatus(request, RequestStatus.APPROVED);
        Instant now = Instant.now();
        RequestStatus previous = request.getStatus();
        request.setStatus(RequestStatus.CLOSED);
        request.setClosedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(history("CLOSED", previous, RequestStatus.CLOSED, null, "Request closed"));
        return requestRepository.save(request);
    }

    public ApprovalRequest archive(String id) {
        ApprovalRequest request = findById(id);
        Instant now = Instant.now();
        request.setArchived(true);
        request.setArchivedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(history("ARCHIVED", request.getStatus(), request.getStatus(), null, "Request archived"));
        return requestRepository.save(request);
    }

    public ApprovalRequest delete(String id) {
        ApprovalRequest request = findById(id);
        Instant now = Instant.now();
        request.setDeleted(true);
        request.setDeletedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        request.getHistory().add(history("DELETED", request.getStatus(), request.getStatus(), null, "Request soft deleted"));
        return requestRepository.save(request);
    }

    public RequestResponseDto toDto(ApprovalRequest request) {
        return new RequestResponseDto(
                request.getId(), request.getRequestNo(), request.getTitle(), request.getDescription(),
                request.getCategory(), request.getPriority(), request.getStatus(), request.getCreatedBy(),
                request.getAssignedReviewer(), request.getSubmittedAt(), request.getSla(),
                request.getEscalatedAt(), request.getDecision(), request.isArchived(), request.isDeleted(),
                request.getHistory(), request.getCreatedAt(), request.getUpdatedAt()
        );
    }

    private void requireStatus(ApprovalRequest request, RequestStatus status) {
        if (request.getStatus() != status) {
            throw new BadRequestException("Request status must be " + status);
        }
    }

    private ApprovalRequest.HistoryEntry history(
            String action, RequestStatus from, RequestStatus to, User actor, String remarks) {
        ApprovalRequest.HistoryEntry entry = new ApprovalRequest.HistoryEntry();
        entry.setAction(action);
        entry.setFromStatus(from);
        entry.setToStatus(to);
        if (actor != null) {
            entry.setPerformedBy(new ApprovalRequest.DecisionActor(
                    actor.getId(), actor.getName(), actor.getRole().name()));
        }
        entry.setRemarks(remarks);
        entry.setAt(Instant.now());
        return entry;
    }
}
