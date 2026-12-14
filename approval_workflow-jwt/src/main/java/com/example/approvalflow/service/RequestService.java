package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.dto.UpdateRequestDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ForbiddenException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
public class RequestService {

    private final RequestRepository requestRepository;
    private final UserService userService;
    private final RequestNumberService requestNumberService;
    private final MongoTemplate mongoTemplate;

    public RequestService(
            RequestRepository requestRepository,
            UserService userService,
            RequestNumberService requestNumberService,
            MongoTemplate mongoTemplate) {
        this.requestRepository = requestRepository;
        this.userService = userService;
        this.requestNumberService = requestNumberService;
        this.mongoTemplate = mongoTemplate;
    }

    public ApprovalRequest create(CreateRequestDto dto, String actingUserId) {
        User creator = userService.findActiveUser(actingUserId);

        Instant now = Instant.now();
        ApprovalRequest request = new ApprovalRequest();
        request.setRequestNo(requestNumberService.next());
        request.setTitle(dto.title().trim());
        request.setDescription(dto.description().trim());
        request.setCategory(dto.category());
        request.setPriority(dto.priority());
        request.setStatus(RequestStatus.DRAFT);
        request.setCreatedBy(new ApprovalRequest.UserSnapshot(creator.getId(), creator.getName()));
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(0);
        List<ApprovalRequest.HistoryEntry> history = new ArrayList<>();
        history.add(history("CREATED", null, RequestStatus.DRAFT, creator, "Request created"));
        request.setHistory(history);
        return requestRepository.save(request);
    }

    public ApprovalRequest update(String id, UpdateRequestDto dto, String actingUserId) {
        User caller = userService.findActiveUser(actingUserId);
        ApprovalRequest request = findActiveRequest(id);
        requireCreator(request, caller, "Only the creator can update this request");
        requireStatus(request, RequestStatus.DRAFT);

        request.setTitle(dto.title().trim());
        request.setDescription(dto.description().trim());
        request.setCategory(dto.category());
        request.setPriority(dto.priority());
        request.setUpdatedAt(Instant.now());
        request.setVersion(request.getVersion() + 1);
        return requestRepository.save(request);
    }

    public Page<ApprovalRequest> findAll(
            RequestStatus status,
            RequestPriority priority,
            RequestCategory category,
            String createdByUserId,
            String assignedReviewerId,
            Pageable pageable,
            String actingUserId) {
        User caller = userService.findActiveUser(actingUserId);

        List<Criteria> criteria = new ArrayList<>();
        criteria.add(Criteria.where("deleted").is(false));

        if (caller.getRole() == Role.USER) {
            criteria.add(Criteria.where("createdBy.userId").is(toMongoId(caller.getId())));
        } else if (createdByUserId != null && !createdByUserId.isBlank()) {
            criteria.add(Criteria.where("createdBy.userId").is(toMongoId(createdByUserId)));
        }

        if (status != null) {
            criteria.add(Criteria.where("status").is(status));
        }
        if (priority != null) {
            criteria.add(Criteria.where("priority").is(priority));
        }
        if (category != null) {
            criteria.add(Criteria.where("category").is(category));
        }
        if (assignedReviewerId != null && !assignedReviewerId.isBlank()) {
            criteria.add(Criteria.where("assignedReviewer.userId").is(toMongoId(assignedReviewerId)));
        }

        Query query = new Query(new Criteria().andOperator(criteria.toArray(new Criteria[0])));
        long total = mongoTemplate.count(query, ApprovalRequest.class);
        query.with(pageable);
        List<ApprovalRequest> results = mongoTemplate.find(query, ApprovalRequest.class);
        return new PageImpl<>(results, pageable, total);
    }

    public ApprovalRequest findById(String id, String actingUserId) {
        User caller = userService.findActiveUser(actingUserId);
        ApprovalRequest request = findActiveRequest(id);
        if (caller.getRole() == Role.USER && !isCreator(request, caller)) {
            throw new ForbiddenException("Cannot view another user's request");
        }
        return request;
    }

    public List<ApprovalRequest> findByUser(String userId, String actingUserId) {
        User caller = userService.findActiveUser(actingUserId);
        if (caller.getRole() == Role.USER && !caller.getId().equals(userId)) {
            throw new ForbiddenException("Cannot view another user's requests");
        }
        userService.findUser(userId);
        return requestRepository.findByCreatedByUserIdAndDeletedFalse(userId);
    }

    public ApprovalRequest submit(String id, SubmitRequestDto dto, String actingUserId) {
        User caller = userService.findActiveUser(actingUserId);
        ApprovalRequest request = findActiveRequest(id);
        requireCreator(request, caller, "Only the creator can submit this request");
        requireStatus(request, RequestStatus.DRAFT);

        if (dto != null && dto.reviewerUserId() != null && !dto.reviewerUserId().isBlank()) {
            User reviewer = userService.findActiveUser(dto.reviewerUserId());
            if (reviewer.getRole() != Role.REVIEWER && reviewer.getRole() != Role.ADMIN) {
                throw new BadRequestException("Reviewer must be an active REVIEWER or ADMIN");
            }
            request.setAssignedReviewer(new ApprovalRequest.UserSnapshot(reviewer.getId(), reviewer.getName()));
        }

        Instant now = Instant.now();
        RequestStatus previous = request.getStatus();
        request.setStatus(RequestStatus.PENDING);
        request.setSubmittedAt(now);
        ApprovalRequest.SlaInfo sla = new ApprovalRequest.SlaInfo();
        sla.setDueAt(now.plus(5, ChronoUnit.DAYS));
        sla.setBreached(false);
        request.setSla(sla);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        ensureHistory(request).add(history("SUBMITTED", previous, RequestStatus.PENDING, caller, "Request submitted"));

        ApprovalRequest saved = requestRepository.save(request);
        userService.adjustActiveRequestCount(caller.getId(), 1);
        return saved;
    }

    public ApprovalRequest assign(String id, String reviewerId, String actingUserId) {
        User admin = userService.findActiveUser(actingUserId);
        requireRole(admin, Role.ADMIN);

        User reviewer = userService.findActiveUser(reviewerId);
        if (reviewer.getRole() != Role.REVIEWER && reviewer.getRole() != Role.ADMIN) {
            throw new BadRequestException("Assignee must be an active REVIEWER or ADMIN");
        }

        ApprovalRequest request = findActiveRequest(id);
        Instant now = Instant.now();
        request.setAssignedReviewer(new ApprovalRequest.UserSnapshot(reviewer.getId(), reviewer.getName()));
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        ensureHistory(request).add(history(
                "ASSIGNED", request.getStatus(), request.getStatus(), admin, "Assigned to " + reviewer.getName()));
        return requestRepository.save(request);
    }

    public ApprovalRequest approve(String id, RequestDecisionDto dto, String actingUserId) {
        return decide(id, dto, actingUserId, "APPROVED");
    }

    public ApprovalRequest reject(String id, RequestDecisionDto dto, String actingUserId) {
        return decide(id, dto, actingUserId, "REJECTED");
    }

    private ApprovalRequest decide(String id, RequestDecisionDto dto, String actingUserId, String outcome) {
        User reviewer = userService.findActiveUser(actingUserId);
        requireRole(reviewer, Role.REVIEWER, Role.ADMIN);

        ApprovalRequest request = findActiveRequest(id);
        if (request.getStatus() != RequestStatus.PENDING
                && request.getStatus() != RequestStatus.ESCALATED) {
            throw new BadRequestException("Only PENDING or ESCALATED requests can be decided");
        }
        requireAssignedReviewerOrAdmin(request, reviewer);

        Instant now = Instant.now();
        RequestStatus previous = request.getStatus();
        RequestStatus target = "APPROVED".equals(outcome) ? RequestStatus.APPROVED : RequestStatus.REJECTED;
        String reason = dto != null ? dto.reason() : null;

        request.setStatus(target);
        ApprovalRequest.Decision decision = new ApprovalRequest.Decision();
        decision.setOutcome(outcome);
        decision.setBy(new ApprovalRequest.DecisionActor(
                reviewer.getId(), reviewer.getName(), reviewer.getRole().name()));
        decision.setReason(reason);
        decision.setAt(now);
        request.setDecision(decision);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        ensureHistory(request).add(history(outcome, previous, target, reviewer, reason));

        ApprovalRequest saved = requestRepository.save(request);
        if (request.getCreatedBy() != null) {
            userService.adjustActiveRequestCount(request.getCreatedBy().getUserId(), -1);
        }
        return saved;
    }

    public ApprovalRequest escalate(String id, String actingUserId) {
        User actor = userService.findActiveUser(actingUserId);
        requireRole(actor, Role.REVIEWER, Role.ADMIN);

        ApprovalRequest request = findActiveRequest(id);
        requireStatus(request, RequestStatus.PENDING);
        requireAssignedReviewerOrAdmin(request, actor);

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
        ensureHistory(request).add(history("ESCALATED", previous, RequestStatus.ESCALATED, actor, "SLA breached"));
        return requestRepository.save(request);
    }

    public ApprovalRequest close(String id, String actingUserId) {
        User admin = userService.findActiveUser(actingUserId);
        requireRole(admin, Role.ADMIN);

        ApprovalRequest request = findActiveRequest(id);
        if (request.getStatus() != RequestStatus.APPROVED && request.getStatus() != RequestStatus.REJECTED) {
            throw new BadRequestException("Only APPROVED or REJECTED requests can be closed");
        }

        Instant now = Instant.now();
        RequestStatus previous = request.getStatus();
        request.setStatus(RequestStatus.CLOSED);
        request.setClosedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        ensureHistory(request).add(history("CLOSED", previous, RequestStatus.CLOSED, admin, "Request closed"));
        return requestRepository.save(request);
    }

    public ApprovalRequest archive(String id, String actingUserId) {
        User admin = userService.findActiveUser(actingUserId);
        requireRole(admin, Role.ADMIN);

        ApprovalRequest request = findActiveRequest(id);
        requireStatus(request, RequestStatus.CLOSED);
        if (request.isArchived()) {
            throw new BadRequestException("Request is already archived");
        }

        Instant now = Instant.now();
        request.setArchived(true);
        request.setArchivedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        ensureHistory(request).add(history("ARCHIVED", request.getStatus(), request.getStatus(), admin, "Request archived"));
        return requestRepository.save(request);
    }

    public ApprovalRequest delete(String id, String actingUserId) {
        User caller = userService.findActiveUser(actingUserId);
        ApprovalRequest request = findActiveRequest(id);
        requireStatus(request, RequestStatus.DRAFT);
        if (caller.getRole() != Role.ADMIN && !isCreator(request, caller)) {
            throw new ForbiddenException("Only the creator or an admin may delete this DRAFT request");
        }

        Instant now = Instant.now();
        request.setDeleted(true);
        request.setDeletedAt(now);
        request.setUpdatedAt(now);
        request.setVersion(request.getVersion() + 1);
        ensureHistory(request).add(history("DELETED", request.getStatus(), request.getStatus(), caller, "Request soft deleted"));
        return requestRepository.save(request);
    }

    public RequestResponseDto toDto(ApprovalRequest request) {
        return new RequestResponseDto(
                request.getId(), request.getRequestNo(), request.getTitle(), request.getDescription(),
                request.getCategory(), request.getPriority(), request.getStatus(), request.getCreatedBy(),
                request.getAssignedReviewer(), request.getSubmittedAt(), request.getSla(),
                request.getEscalatedAt(), request.getDecision(), request.getClosedAt(),
                request.isArchived(), request.isDeleted(),
                request.getHistory(), request.getCreatedAt(), request.getUpdatedAt()
        );
    }

    private ApprovalRequest findActiveRequest(String id) {
        ApprovalRequest request = requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Request not found"));
        if (request.isDeleted()) {
            throw new ResourceNotFoundException("Request not found");
        }
        return request;
    }

    private boolean isCreator(ApprovalRequest request, User user) {
        return request.getCreatedBy() != null && user.getId().equals(request.getCreatedBy().getUserId());
    }

    private void requireCreator(ApprovalRequest request, User user, String message) {
        if (!isCreator(request, user)) {
            throw new ForbiddenException(message);
        }
    }

    private void requireRole(User user, Role... allowed) {
        for (Role role : allowed) {
            if (user.getRole() == role) {
                return;
            }
        }
        throw new ForbiddenException(allowed.length == 1
                ? allowed[0].name() + " role required"
                : "REVIEWER or ADMIN role required");
    }

    private void requireAssignedReviewerOrAdmin(ApprovalRequest request, User user) {
        if (request.getAssignedReviewer() != null
                && user.getRole() != Role.ADMIN
                && !user.getId().equals(request.getAssignedReviewer().getUserId())) {
            throw new ForbiddenException("Request is assigned to another reviewer");
        }
    }

    private void requireStatus(ApprovalRequest request, RequestStatus status) {
        if (request.getStatus() != status) {
            throw new BadRequestException("Request status must be " + status);
        }
    }

    private List<ApprovalRequest.HistoryEntry> ensureHistory(ApprovalRequest request) {
        if (request.getHistory() == null) {
            request.setHistory(new ArrayList<>());
        }
        return request.getHistory();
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

    private static Object toMongoId(String id) {
        return ObjectId.isValid(id) ? new ObjectId(id) : id;
    }
}
