package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ForbiddenException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.util.ArrayList;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RequestServiceTest {

    @Mock
    private RequestRepository requestRepository;

    @Mock
    private UserService userService;

    @Mock
    private RequestNumberService requestNumberService;

    @Mock
    private MongoTemplate mongoTemplate;

    private RequestService requestService;
    private User creator;
    private User otherUser;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        requestService = new RequestService(requestRepository, userService, requestNumberService, mongoTemplate);

        creator = user("6744b0a1f1a2b3c4d5e6f004", "Asha Nair", Role.USER);
        otherUser = user("6744b0a1f1a2b3c4d5e6f005", "Karthik Raj", Role.USER);
        reviewer = user("6744b0a1f1a2b3c4d5e6f002", "Ravi Kumar", Role.REVIEWER);
        admin = user("6744b0a1f1a2b3c4d5e6f001", "Priya Sharma", Role.ADMIN);
    }

    @Test
    void createSubmitApproveCloseArchiveWorkflowSucceeds() {
        when(userService.findActiveUser(creator.getId())).thenReturn(creator);
        when(userService.findActiveUser(reviewer.getId())).thenReturn(reviewer);
        when(userService.findActiveUser(admin.getId())).thenReturn(admin);
        when(requestNumberService.next()).thenReturn("REQ-2026-ABC123");
        when(requestRepository.save(any(ApprovalRequest.class))).thenAnswer(inv -> {
            ApprovalRequest r = inv.getArgument(0);
            if (r.getId() == null) {
                r.setId("req-1");
            }
            return r;
        });

        ApprovalRequest created = requestService.create(
                new CreateRequestDto("Laptop Upgrade", "Need 32GB RAM", RequestCategory.IT, RequestPriority.HIGH),
                creator.getId());

        assertThat(created.getStatus()).isEqualTo(RequestStatus.DRAFT);
        assertThat(created.getCreatedBy().getUserId()).isEqualTo(creator.getId());
        assertThat(created.getHistory()).hasSize(1);

        when(requestRepository.findById("req-1")).thenReturn(Optional.of(created));

        ApprovalRequest submitted = requestService.submit("req-1", new SubmitRequestDto(reviewer.getId()), creator.getId());
        assertThat(submitted.getStatus()).isEqualTo(RequestStatus.PENDING);
        assertThat(submitted.getAssignedReviewer().getUserId()).isEqualTo(reviewer.getId());
        verify(userService).adjustActiveRequestCount(creator.getId(), 1);

        ApprovalRequest approved = requestService.approve("req-1", new RequestDecisionDto("Approved for Q4"), reviewer.getId());
        assertThat(approved.getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThat(approved.getDecision().getBy().getUserId()).isEqualTo(reviewer.getId());
        verify(userService).adjustActiveRequestCount(creator.getId(), -1);

        ApprovalRequest closed = requestService.close("req-1", admin.getId());
        assertThat(closed.getStatus()).isEqualTo(RequestStatus.CLOSED);
        assertThat(closed.getClosedAt()).isNotNull();

        ApprovalRequest archived = requestService.archive("req-1", admin.getId());
        assertThat(archived.isArchived()).isTrue();
        assertThat(archived.getHistory()).hasSize(5);
    }

    @Test
    void enforcesOwnershipAndAssignedReviewerRules() {
        ApprovalRequest request = new ApprovalRequest();
        request.setId("req-2");
        request.setStatus(RequestStatus.DRAFT);
        request.setCreatedBy(new ApprovalRequest.UserSnapshot(creator.getId(), creator.getName()));
        request.setHistory(new ArrayList<>());

        when(userService.findActiveUser(otherUser.getId())).thenReturn(otherUser);
        when(requestRepository.findById("req-2")).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> requestService.findById("req-2", otherUser.getId()))
                .isInstanceOf(ForbiddenException.class);

        assertThatThrownBy(() -> requestService.submit("req-2", null, otherUser.getId()))
                .isInstanceOf(ForbiddenException.class);

        request.setStatus(RequestStatus.PENDING);
        request.setAssignedReviewer(new ApprovalRequest.UserSnapshot("other-reviewer", "Meena Iyer"));
        when(userService.findActiveUser(reviewer.getId())).thenReturn(reviewer);

        assertThatThrownBy(() -> requestService.approve("req-2", new RequestDecisionDto("ok"), reviewer.getId()))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void softDeleteOnlyPermitsDraft() {
        ApprovalRequest request = new ApprovalRequest();
        request.setId("req-3");
        request.setStatus(RequestStatus.PENDING);
        request.setCreatedBy(new ApprovalRequest.UserSnapshot(creator.getId(), creator.getName()));

        when(userService.findActiveUser(creator.getId())).thenReturn(creator);
        when(requestRepository.findById("req-3")).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> requestService.delete("req-3", creator.getId()))
                .isInstanceOf(BadRequestException.class);
    }

    private static User user(String id, String name, Role role) {
        User u = new User();
        u.setId(id);
        u.setName(name);
        u.setEmail(name.toLowerCase().replace(" ", "") + "@approvalflow.test");
        u.setRole(role);
        u.setActive(true);
        return u;
    }
}
