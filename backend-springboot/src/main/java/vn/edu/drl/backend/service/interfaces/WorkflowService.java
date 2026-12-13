package vn.edu.drl.backend.service.interfaces;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.request.ClassApproveRequest;
import vn.edu.drl.backend.dto.request.DeanApproveBatchRequest;
import vn.edu.drl.backend.dto.request.RejectRequest;
import vn.edu.drl.backend.dto.response.DeanApproveBatchResponse;
import vn.edu.drl.backend.dto.response.WorkflowDetailResponse;
import vn.edu.drl.backend.dto.response.WorkflowQueueItemResponse;
import vn.edu.drl.backend.enu.NotificationType;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.engine.*;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;


import vn.edu.drl.backend.dto.response.DeanBatchResponse;

public interface WorkflowService {
    Page<WorkflowQueueItemResponse> getPendingQueue(Long userId, Pageable pageable);
    default Page<WorkflowQueueItemResponse> getPendingQueue(Long userId, Pageable pageable, String tab) {
        return getPendingQueue(userId, pageable);
    }
    WorkflowDetailResponse getFormDetail(Long userId, Long formId);
    default void saveClassReviewDraft(Long userId, Long formId, ClassApproveRequest request) {}
    void classApprove(Long userId, Long formId, ClassApproveRequest request, String ipAddress);
    void rejectForm(Long userId, Long formId, RejectRequest request);
    DeanApproveBatchResponse deanApproveBatch(Long userId, DeanApproveBatchRequest request, String ipAddress);
    List<DeanBatchResponse> getDeanBatches(Long userId);
    List<WorkflowQueueItemResponse> getBatchForms(Long userId, String classId, String status);
    Map<String, Object> triggerClassLeaderReminders();
    Map<String, Object> triggerDeanReminders();
}
