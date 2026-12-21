package vn.edu.drl.backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.drl.backend.dao.FieldMasterRepository;
import vn.edu.drl.backend.dao.FormVersionRepository;
import vn.edu.drl.backend.dao.ProfileCorrectionRequestRepository;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.request.RejectRequest;
import vn.edu.drl.backend.dto.response.AdminApprovalItemResponse;
import vn.edu.drl.backend.enu.FormVersionStatus;
import vn.edu.drl.backend.enu.NotificationType;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.FieldMaster;
import vn.edu.drl.backend.model.FormVersion;
import vn.edu.drl.backend.model.ProfileCorrectionRequest;
import vn.edu.drl.backend.model.ScoreForm;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.security.SecurityUtils;
import vn.edu.drl.backend.service.interfaces.AdminApprovalService;
import vn.edu.drl.backend.service.interfaces.FormVersionService;
import vn.edu.drl.backend.service.interfaces.NotificationService;
import vn.edu.drl.backend.service.interfaces.WorkflowService;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminApprovalServiceImpl implements AdminApprovalService {

    private final FormVersionRepository formVersionRepository;
    private final FieldMasterRepository fieldMasterRepository;
    private final ScoreFormRepository scoreFormRepository;
    private final FormVersionService formVersionService;
    private final WorkflowService workflowService;
    private final UserRepository userRepository;
    private final ProfileCorrectionRequestRepository profileCorrectionRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private vn.edu.drl.backend.dao.AuditLogRepository auditLogRepository;
    private final NotificationService notificationService;

    @Override
    @Transactional(readOnly = true)
    public List<AdminApprovalItemResponse> getPendingQueue(String tab) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        List<AdminApprovalItemResponse> items = new ArrayList<>();
        boolean isPendingOnly = !"ALL".equalsIgnoreCase(tab);

        // 1. Form Versions
        List<FormVersion> forms = isPendingOnly
                ? formVersionRepository.findByStatus(FormVersionStatus.DRAFT)
                : formVersionRepository.findAll();

        for (FormVersion f : forms) {
            boolean isOwn = f.getCreatedBy() != null && f.getCreatedBy().getId().equals(currentUserId);
            items.add(AdminApprovalItemResponse.builder()
                    .id(f.getId())
                    .type("FORM_VERSION")
                    .typeName("Phiên bản biểu mẫu")
                    .code(f.getFormCode() + "-" + f.getVersionNo())
                    .name(f.getFormName())
                    .requestType(f.getStatus() == FormVersionStatus.DRAFT ? "Yêu cầu kích hoạt" : "Hoạt động")
                    .owner(f.getCreatedBy() != null ? f.getCreatedBy().getFullName() : "Quản trị viên")
                    .ownerId(f.getCreatedBy() != null ? f.getCreatedBy().getId() : null)
                    .date(f.getCreatedAt() != null ? f.getCreatedAt() : Instant.now())
                    .own(isOwn)
                    .status(f.getStatus().name())
                    .description("Phiên bản biểu mẫu đánh giá ĐRL cho sinh viên")
                    .build());
        }

        // 2. Field Codes
        List<FieldMaster> fields = isPendingOnly
                ? fieldMasterRepository.findByIsActive(false)
                : fieldMasterRepository.findAll();

        for (FieldMaster fm : fields) {
            items.add(AdminApprovalItemResponse.builder()
                    .id(fm.getId())
                    .type("FIELD_CODE")
                    .typeName("Trường thông tin")
                    .code(fm.getFieldCode())
                    .name(fm.getFieldName())
                    .requestType(Boolean.TRUE.equals(fm.getIsActive()) ? "Hoạt động" : "Yêu cầu kích hoạt")
                    .owner("Quản trị viên")
                    .ownerId(null)
                    .date(fm.getCreatedAt() != null ? fm.getCreatedAt() : Instant.now())
                    .own(false)
                    .status(Boolean.TRUE.equals(fm.getIsActive()) ? "ACTIVE" : "INACTIVE")
                    .description(fm.getDescription() != null ? fm.getDescription() : "Trường dữ liệu tiêu chí đánh giá")
                    .build());
        }

        // 3. Score Forms
        List<ScoreForm> scoreForms = isPendingOnly
                ? scoreFormRepository.findByStatusIn(List.of(ScoreFormStatus.SUBMITTED, ScoreFormStatus.CLASS_APPROVED))
                : scoreFormRepository.findAll();

        for (ScoreForm sf : scoreForms) {
            String studentName = sf.getStudent() != null ? sf.getStudent().getFullName() : "Sinh viên";
            String studentCode = sf.getStudent() != null ? sf.getStudent().getUserCode() : "SV-" + sf.getId();
            String reqType = sf.getStatus() == ScoreFormStatus.CLASS_APPROVED
                    ? "Duyệt cấp Khoa/Trường"
                    : sf.getStatus() == ScoreFormStatus.SUBMITTED ? "Duyệt cấp Lớp" : sf.getStatus().name();

            items.add(AdminApprovalItemResponse.builder()
                    .id(sf.getId())
                    .type("SCORE_FORM")
                    .typeName("Phiếu điểm rèn luyện")
                    .code(studentCode)
                    .name(studentName + " (" + (sf.getStudent() != null && sf.getStudent().getClassEntity() != null ? sf.getStudent().getClassEntity().getClassName() : "") + ")")
                    .requestType(reqType)
                    .owner(studentName)
                    .ownerId(sf.getStudent() != null ? sf.getStudent().getId() : null)
                    .date(sf.getUpdatedAt() != null ? sf.getUpdatedAt() : sf.getCreatedAt())
                    .own(false)
                    .status(sf.getStatus().name())
                    .description("Điểm SV: " + (sf.getStudentTotal() != null ? sf.getStudentTotal() : "0") + " | Điểm Lớp: " + (sf.getClassTotal() != null ? sf.getClassTotal() : "Chưa chấm"))
                    .build());
        }

        // 4. Profile Correction Requests (UC-AUTH-05)
        List<ProfileCorrectionRequest> corrections = isPendingOnly
                ? profileCorrectionRepository.findByStatusOrderByCreatedAtDesc("PENDING")
                : profileCorrectionRepository.findAllByOrderByCreatedAtDesc();

        for (ProfileCorrectionRequest pcr : corrections) {
            User reqUser = pcr.getUser();
            items.add(AdminApprovalItemResponse.builder()
                    .id(pcr.getId())
                    .type("PROFILE_CORRECTION")
                    .typeName("Điều chỉnh hồ sơ cá nhân")
                    .code(reqUser != null && reqUser.getUserCode() != null ? reqUser.getUserCode() : ("HS-" + pcr.getId()))
                    .name((reqUser != null ? reqUser.getFullName() : "Người dùng") + " • " + (pcr.getFieldLabel() != null ? pcr.getFieldLabel() : pcr.getFieldName()))
                    .requestType("Báo sai sót thông tin")
                    .owner(reqUser != null ? reqUser.getFullName() : "Người dùng")
                    .ownerId(reqUser != null ? reqUser.getId() : null)
                    .date(pcr.getCreatedAt() != null ? pcr.getCreatedAt() : Instant.now())
                    .own(false)
                    .status(pcr.getStatus())
                    .description("Đề nghị sửa '" + (pcr.getCurrentValue() != null ? pcr.getCurrentValue() : "—") + "' → '" + pcr.getRequestedValue() + "'. Lý do: " + pcr.getReason())
                    .build());
        }

        // Sort newest first
        items.sort(Comparator.comparing(AdminApprovalItemResponse::getDate, Comparator.nullsLast(Comparator.reverseOrder())));
        return items;
    }

    @Override
    @Transactional
    public void approve(String type, Long id, String reason) {
        Long currentUserId = SecurityUtils.getCurrentUserId();

        if ("FORM_VERSION".equalsIgnoreCase(type)) {
            FormVersion form = formVersionRepository.findById(id)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy phiên bản biểu mẫu"));
            formVersionService.activateTemplate(id, reason);
        } else if ("FIELD_CODE".equalsIgnoreCase(type)) {
            FieldMaster field = fieldMasterRepository.findById(id)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy trường thông tin"));
            field.setIsActive(true);
            fieldMasterRepository.save(field);
        } else if ("SCORE_FORM".equalsIgnoreCase(type)) {
            ScoreForm form = scoreFormRepository.findById(id)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy phiếu điểm rèn luyện"));
            if (Boolean.TRUE.equals(form.getIsLocked())) {
                throw new RuntimeException("409 CONFLICT: Phiếu đã bị khóa, không thể phê duyệt.");
            }
            if (form.getStatus() != ScoreFormStatus.SUBMITTED && form.getStatus() != ScoreFormStatus.CLASS_APPROVED) {
                throw new RuntimeException("422: Chỉ có thể phê duyệt phiếu đang ở trạng thái chờ duyệt (SUBMITTED hoặc CLASS_APPROVED).");
            }
            ScoreFormStatus oldStatus = form.getStatus();
            java.math.BigDecimal finalTotal = form.getClassTotal() != null
                    ? form.getClassTotal()
                    : (form.getStudentTotal() != null ? form.getStudentTotal() : java.math.BigDecimal.ZERO);
            form.setFinalTotal(finalTotal);
            form.setRanking(calculateRanking(finalTotal));
            form.setStatus(ScoreFormStatus.DEAN_APPROVED);
            form.setIsLocked(true);
            scoreFormRepository.save(form);

            if (auditLogRepository != null) {
                User reviewer = currentUserId != null ? userRepository.findById(currentUserId).orElse(null) : null;
                vn.edu.drl.backend.model.AuditLog audit = new vn.edu.drl.backend.model.AuditLog();
                audit.setScoreForm(form);
                audit.setUser(reviewer);
                audit.setAction("ADMIN_APPROVE_FORM");
                audit.setFromStatus(oldStatus.name());
                audit.setToStatus(ScoreFormStatus.DEAN_APPROVED.name());
                audit.setNote(reason != null && !reason.isBlank() ? reason : "Quản trị viên phê duyệt trực tiếp từ hàng đợi.");
                auditLogRepository.save(audit);
            }
            if (form.getStudent() != null) {
                notificationService.createNotification(
                        form.getStudent().getId(),
                        "Phiếu ĐRL đã được phê duyệt",
                        "Phiếu đánh giá điểm rèn luyện của bạn đã được phê duyệt hoàn tất (" + finalTotal + " điểm - " + form.getRanking() + ").",
                        NotificationType.APPROVE,
                        "/student/submissions/" + form.getId()
                );
            }
        } else if ("PROFILE_CORRECTION".equalsIgnoreCase(type)) {
            ProfileCorrectionRequest pcr = profileCorrectionRepository.findById(id)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy yêu cầu điều chỉnh hồ sơ"));
            User targetUser = pcr.getUser();
            User reviewer = currentUserId != null ? userRepository.findById(currentUserId).orElse(null) : null;
            if (targetUser != null && pcr.getRequestedValue() != null) {
                String val = pcr.getRequestedValue().trim();
                switch (pcr.getFieldName()) {
                    case "fullName" -> targetUser.setFullName(val);
                    case "userCode" -> targetUser.setUserCode(val);
                    case "academicCohort" -> targetUser.setAcademicCohort(val);
                    case "dob" -> {
                        try {
                            targetUser.setDob(LocalDate.parse(val));
                        } catch (Exception ignored) {}
                    }
                    default -> {}
                }
                userRepository.save(targetUser);
            }
            pcr.setStatus("APPROVED");
            pcr.setAdminNote(reason != null && !reason.isBlank() ? reason : "Đã xác minh và cập nhật dữ liệu hồ sơ.");
            pcr.setReviewedBy(reviewer);
            pcr.setReviewedAt(Instant.now());
            profileCorrectionRepository.save(pcr);
            if (targetUser != null) {
                notificationService.createNotification(
                        targetUser.getId(),
                        "Yêu cầu điều chỉnh hồ sơ đã được phê duyệt",
                        "Yêu cầu chỉnh sửa trường '" + pcr.getFieldLabel() + "' đã được Quản trị viên phê duyệt.",
                        NotificationType.APPROVE,
                        "/profile"
                );
            }
        } else {
            throw new RuntimeException("Loại đối tượng không hợp lệ: " + type);
        }
    }

    @Override
    @Transactional
    public void reject(String type, Long id, String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            throw new RuntimeException("ERR-035: Vui lòng nhập lý do từ chối.");
        }
        Long currentUserId = SecurityUtils.getCurrentUserId();

        if ("FORM_VERSION".equalsIgnoreCase(type)) {
            FormVersion form = formVersionRepository.findById(id)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy phiên bản biểu mẫu"));
            if (form.getStatus() == FormVersionStatus.DRAFT) {
                form.setStatus(FormVersionStatus.INACTIVE);
                formVersionRepository.save(form);
            } else {
                formVersionService.deactivateTemplate(id, reason);
            }
        } else if ("FIELD_CODE".equalsIgnoreCase(type)) {
            FieldMaster field = fieldMasterRepository.findById(id)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy trường thông tin"));
            field.setIsActive(false);
            fieldMasterRepository.save(field);
        } else if ("SCORE_FORM".equalsIgnoreCase(type)) {
            RejectRequest req = new RejectRequest();
            req.setReason(reason);
            workflowService.rejectForm(currentUserId, id, req);
        } else if ("PROFILE_CORRECTION".equalsIgnoreCase(type)) {
            ProfileCorrectionRequest pcr = profileCorrectionRepository.findById(id)
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy yêu cầu điều chỉnh hồ sơ"));
            User reviewer = currentUserId != null ? userRepository.findById(currentUserId).orElse(null) : null;
            pcr.setStatus("REJECTED");
            pcr.setAdminNote(reason != null && !reason.isBlank() ? reason : "Thông tin chưa đủ căn cứ điều chỉnh.");
            pcr.setReviewedBy(reviewer);
            pcr.setReviewedAt(Instant.now());
            profileCorrectionRepository.save(pcr);
            if (pcr.getUser() != null) {
                notificationService.createNotification(
                        pcr.getUser().getId(),
                        "Yêu cầu điều chỉnh hồ sơ bị từ chối",
                        "Yêu cầu chỉnh sửa trường '" + pcr.getFieldLabel() + "' bị từ chối. Lý do: " + pcr.getAdminNote(),
                        NotificationType.REJECT,
                        "/profile"
                );
            }
        } else {
            throw new RuntimeException("Loại đối tượng không hợp lệ: " + type);
        }
    }

    private String calculateRanking(java.math.BigDecimal score) {
        if (score == null) return "Kém";
        int s = score.intValue();
        if (s >= 90) return "Xuất sắc";
        if (s >= 80) return "Tốt";
        if (s >= 65) return "Khá";
        if (s >= 50) return "Trung bình";
        if (s >= 35) return "Yếu";
        return "Kém";
    }
}
