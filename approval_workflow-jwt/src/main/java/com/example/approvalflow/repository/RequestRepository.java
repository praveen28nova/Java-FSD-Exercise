package com.example.approvalflow.repository;

import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.model.ApprovalRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RequestRepository extends MongoRepository<ApprovalRequest, String> {
    Optional<ApprovalRequest> findByRequestNo(String requestNo);
    List<ApprovalRequest> findByCreatedByUserIdAndDeletedFalse(String userId);
    Page<ApprovalRequest> findByCreatedByUserIdAndDeletedFalse(String userId, Pageable pageable);
    List<ApprovalRequest> findByAssignedReviewerUserIdAndStatusAndDeletedFalse(String reviewerId, RequestStatus status);
    boolean existsByRequestNo(String requestNo);
    Page<ApprovalRequest> findByDeletedFalse(Pageable pageable);
}
