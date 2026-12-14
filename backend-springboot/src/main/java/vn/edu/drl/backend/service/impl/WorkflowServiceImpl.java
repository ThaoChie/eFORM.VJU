package vn.edu.drl.backend.service.impl;

import vn.edu.drl.backend.service.interfaces.*;

import vn.edu.drl.backend.service.interfaces.WorkflowService;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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

@Service
@RequiredArgsConstructor
public class WorkflowServiceImpl implements WorkflowService {
    private final ScoreFormRepository scoreFormRepository;
    private final ScoreFormDetailRepository scoreFormDetailRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final SignatureLogRepository signatureLogRepository;
    private final PythonRenderClient renderClient;
    private final PdfSignatureEngine signatureEngine;
    private final PdfLockEngine lockEngine;
    private final PdfHashEngine hashEngine;
    private final StorageService storageService;
    private final WorkflowBatchHelperService batchHelperService;
    private final ClassRepository classRepository;
    private final vn.edu.drl.backend.service.interfaces.EmailService emailService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private AuditLogRepository auditLogRepository;

    private boolean isDeputyPosition(User u) {
        return u != null && u.getPositionTitle() != null && u.getPositionTitle().toLowerCase().contains("lớp phó");
    }

    private boolean isHeadLeaderPosition(User u) {
        return u != null && u.getRole() == Role.CLASS_LEADER
                && u.getPositionTitle() != null && u.getPositionTitle().toLowerCase().contains("lớp trưởng");
    }

    private void assertCanAccessFormScope(User reviewer, ScoreForm form, boolean requireClassReviewEligibility) {
        if (reviewer == null || form == null) {
            throw new org.springframework.security.access.AccessDeniedException("403 FORBIDDEN_SCOPE: Không đủ quyền truy cập");
        }
        if (reviewer.getRole() == Role.ADMIN) {
            return;
        }
        User owner = form.getStudent();
        if (reviewer.getRole() == Role.CLASS_LEADER) {
            Long reviewerClassId = reviewer.getClassEntity() != null ? reviewer.getClassEntity().getId() : null;
            Long ownerClassId = (owner != null && owner.getClassEntity() != null) ? owner.getClassEntity().getId() : null;
            if (reviewerClassId == null || !reviewerClassId.equals(ownerClassId)) {
                throw new org.springframework.security.access.AccessDeniedException("403 FORBIDDEN_SCOPE: Bạn không có quyền truy cập phiếu của lớp khác");
            }
            if (requireClassReviewEligibility) {
                if (owner != null && owner.getId() != null && owner.getId().equals(reviewer.getId())) {
                    throw new vn.edu.drl.backend.exception.BusinessException("ERR-028: Bạn không được duyệt phiếu của chính mình.");
                }
                if (isHeadLeaderPosition(owner) && !isDeputyPosition(reviewer)) {
                    throw new vn.edu.drl.backend.exception.BusinessException("BUS-CLS02-02: Phiếu của Lớp trưởng chỉ do Lớp phó thẩm định và phê duyệt.");
                }
            }
            return;
        }
        if (reviewer.getRole() == Role.DEAN) {
            Long reviewerDeptId = reviewer.getDepartment() != null ? reviewer.getDepartment().getId() : null;
            Long ownerDeptId = (owner != null && owner.getDepartment() != null) ? owner.getDepartment().getId() : null;
            if (reviewerDeptId == null || !reviewerDeptId.equals(ownerDeptId)) {
                throw new org.springframework.security.access.AccessDeniedException("403 FORBIDDEN_SCOPE: Bạn không có quyền truy cập phiếu của khoa khác");
            }
            return;
        }
        throw new org.springframework.security.access.AccessDeniedException("403 FORBIDDEN_SCOPE: Không đủ quyền truy cập");
    }

    @Transactional(readOnly = true)
    public Page<WorkflowQueueItemResponse> getPendingQueue(Long userId, Pageable pageable) {
        return getPendingQueue(userId, pageable, "PENDING");
    }

    @Override
    @Transactional(readOnly = true)
    public Page<WorkflowQueueItemResponse> getPendingQueue(Long userId, Pageable pageable, String tab) {
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User not found"));
        Page<ScoreForm> forms;

        if (user.getRole() == Role.CLASS_LEADER) {
            Long classId = user.getClassEntity() != null ? user.getClassEntity().getId() : null;
            if (classId == null) {
                throw new org.springframework.security.access.AccessDeniedException("403 FORBIDDEN_SCOPE: Tài khoản cán bộ lớp chưa được gán lớp quản lý");
            }
            if ("PROCESSED".equalsIgnoreCase(tab)) {
                forms = scoreFormRepository.findProcessedQueueForClassReviewer(
                        List.of(ScoreFormStatus.CLASS_APPROVED, ScoreFormStatus.DEAN_APPROVED, ScoreFormStatus.REJECTED),
                        classId, userId, pageable);
            } else {
                // BUS-CLS02-04: Prevent conflict of interest - reviewer's own form must NEVER appear in their queue
                forms = scoreFormRepository.findPendingQueueForClassReviewer(ScoreFormStatus.SUBMITTED, classId, userId, pageable);
                boolean reviewerIsDeputy = isDeputyPosition(user);
                if (!reviewerIsDeputy) {
                    List<ScoreForm> filtered = forms.getContent().stream()
                            .filter(f -> !isHeadLeaderPosition(f.getStudent()))
                            .collect(Collectors.toList());
                    forms = new org.springframework.data.domain.PageImpl<>(filtered, pageable, filtered.size());
                }
            }
        } else if (user.getRole() == Role.DEAN) {
            Long deptId = user.getDepartment() != null ? user.getDepartment().getId() : null;
            if (deptId == null) {
                forms = Page.empty(pageable);
            } else {
                forms = scoreFormRepository.findByStatusAndStudentDepartmentId(ScoreFormStatus.CLASS_APPROVED, deptId, pageable);
            }
        } else if (user.getRole() == Role.ADMIN) {
            forms = scoreFormRepository.findAll(pageable);
        } else {
            throw new RuntimeException("Invalid role for pending queue");
        }

        return forms.map(f -> {
            WorkflowQueueItemResponse dto = new WorkflowQueueItemResponse();
            dto.setId(f.getId());
            dto.setStudentId(f.getStudent() != null ? f.getStudent().getId() : null);
            dto.setStudentCode(f.getStudent() != null ? f.getStudent().getUserCode() : "");
            dto.setStudentName(f.getStudent() != null ? f.getStudent().getFullName() : "Sinh viên");
            dto.setStudentPositionTitle(f.getStudent() != null ? f.getStudent().getPositionTitle() : null);
            dto.setClassName(f.getStudent() != null && f.getStudent().getClassEntity() != null ? f.getStudent().getClassEntity().getClassName() : "");
            dto.setStatus(f.getStatus());
            dto.setStudentTotal(f.getStudentTotal());
            dto.setClassTotal(f.getClassTotal());
            dto.setHasDraftReview(f.getStatus() == ScoreFormStatus.SUBMITTED && f.getClassTotal() != null);
            dto.setSubmittedAt(f.getUpdatedAt() != null ? f.getUpdatedAt() : f.getCreatedAt());
            if ("PROCESSED".equalsIgnoreCase(tab) && auditLogRepository != null) {
                auditLogRepository.findByScoreFormIdOrderByCreatedAtDesc(f.getId()).stream()
                        .filter(a -> "CLASS_APPROVE".equalsIgnoreCase(a.getAction()) || "REJECT".equalsIgnoreCase(a.getAction()))
                        .findFirst()
                        .ifPresent(a -> {
                            dto.setProcessedBy(a.getUser() != null ? a.getUser().getFullName() : "Cán bộ lớp");
                            dto.setProcessedAt(a.getCreatedAt());
                        });
            }
            return dto;
        });
    }

    @Transactional(readOnly = true)
    public WorkflowDetailResponse getFormDetail(Long userId, Long formId) {
        User user = userRepository.findById(userId).orElseThrow();
        ScoreForm form = scoreFormRepository.findById(formId).orElseThrow(() -> new RuntimeException("Form not found"));

        assertCanAccessFormScope(user, form, false);

        User st = form.getStudent();
        vn.edu.drl.backend.model.ClassEntity c = (st != null) ? st.getClassEntity() : null;
        String cohort = (c != null && c.getAcademicCohort() != null && !c.getAcademicCohort().trim().isEmpty())
                ? c.getAcademicCohort()
                : (st != null && st.getAcademicCohort() != null ? st.getAcademicCohort() : "2023 - 2027");
        String majorName = (c != null && c.getMajor() != null)
                ? c.getMajor().getMajorName()
                : (st != null && st.getMajor() != null ? st.getMajor().getMajorName() : "Công nghệ Thông tin");
        String deptName = (c != null && c.getDepartment() != null)
                ? c.getDepartment().getDeptName()
                : (st != null && st.getDepartment() != null ? st.getDepartment().getDeptName() : "Khoa Công nghệ Thông tin");

        WorkflowDetailResponse res = new WorkflowDetailResponse();
        res.setScoreFormId(form.getId());
        res.setStudentId(st != null ? st.getId() : null);
        res.setIsSelfReview(st != null && st.getId().equals(userId));
        res.setStudentName(st != null ? st.getFullName() : "Sinh viên");
        res.setStudentCode(st != null ? st.getUserCode() : "");
        res.setDob(st != null ? st.getDob() : null);
        res.setClassName(c != null ? c.getClassName() : "");
        res.setMajorName(majorName);
        res.setDepartmentName(deptName);
        res.setAcademicCohort(cohort);
        res.setSemesterName(form.getSemester() != null ? form.getSemester().getSemesterName() : "Học kỳ 1, năm học 2026-2027");
        res.setSemesterId(form.getSemester() != null ? form.getSemester().getId() : null);
        res.setHasDraftReview(form.getStatus() == ScoreFormStatus.SUBMITTED && form.getClassTotal() != null);
        res.setRanking(form.getRanking());
        res.setStatus(form.getStatus());
        res.setStudentTotal(form.getStudentTotal());
        res.setClassTotal(form.getClassTotal());
        res.setFinalTotal(form.getFinalTotal());
        res.setTemplateLayoutJson(form.getFormVersion() != null ? form.getFormVersion().getTemplateLayoutJson() : null);

        List<SignatureLog> sigLogs = signatureLogRepository.findByScoreFormId(form.getId());
        for (SignatureLog sl : sigLogs) {
            if (Boolean.TRUE.equals(sl.getIsRevoked())) continue;
            if (sl.getSignOrder() != null && sl.getSignOrder() == 1) {
                String img = sl.getSignatureImgUrl();
                if (img != null && !img.contains("CONFIRMED") && !img.contains("DIGITALLY") && !img.trim().isEmpty()) {
                    res.setStudentSignature(vn.edu.drl.backend.service.engine.ImageConversionUtils.ensureStandardWebImage(img));
                }
            } else if (sl.getSignOrder() != null && sl.getSignOrder() == 2) {
                String img = sl.getSignatureImgUrl();
                if (img != null && !img.contains("CONFIRMED") && !img.contains("DIGITALLY") && !img.trim().isEmpty()) {
                    res.setClassSignature(vn.edu.drl.backend.service.engine.ImageConversionUtils.ensureStandardWebImage(img));
                }
                if (sl.getSigner() != null) {
                    res.setClassLeaderName(sl.getSigner().getFullName());
                }
            } else if ((sl.getSignOrder() != null && sl.getSignOrder() == 3) || sl.getSignerRole() == Role.DEAN) {
                String img = sl.getSignatureImgUrl();
                if (img != null && !img.contains("CONFIRMED") && !img.contains("DIGITALLY") && !img.trim().isEmpty()) {
                    res.setDeanSignature(vn.edu.drl.backend.service.engine.ImageConversionUtils.ensureStandardWebImage(img));
                }
                if (sl.getSigner() != null) {
                    res.setDeanName(sl.getSigner().getFullName());
                }
            }
        }
        if ((res.getStudentSignature() == null || res.getStudentSignature().trim().isEmpty()) && form.getStudent() != null) {
            res.setStudentSignature(vn.edu.drl.backend.service.engine.ImageConversionUtils.ensureStandardWebImage(form.getStudent().getSignatureSpecimenUrl()));
        }

        // If form is approved by class or faculty, fallback to enrolled class leader signature if not yet set in sigLog
        if ((res.getClassSignature() == null || res.getClassSignature().trim().isEmpty()) &&
                (form.getStatus() == ScoreFormStatus.CLASS_APPROVED || form.getStatus() == ScoreFormStatus.DEAN_APPROVED)) {
            if (form.getStudent() != null && form.getStudent().getClassEntity() != null) {
                List<User> leaders = userRepository.findByClassEntityIdAndRole(form.getStudent().getClassEntity().getId(), Role.CLASS_LEADER);
                if (!leaders.isEmpty()) {
                    User cl = leaders.get(0);
                    if (cl.getSignatureSpecimenUrl() != null && !cl.getSignatureSpecimenUrl().trim().isEmpty()) {
                        res.setClassSignature(vn.edu.drl.backend.service.engine.ImageConversionUtils.ensureStandardWebImage(cl.getSignatureSpecimenUrl()));
                    }
                    if (res.getClassLeaderName() == null || res.getClassLeaderName().trim().isEmpty()) {
                        res.setClassLeaderName(cl.getFullName());
                    }
                }
            }
        }

        // If form is approved by dean, fallback to enrolled dean signature if not yet set in sigLog
        if ((res.getDeanSignature() == null || res.getDeanSignature().trim().isEmpty()) && form.getStatus() == ScoreFormStatus.DEAN_APPROVED) {
            if (form.getStudent() != null && form.getStudent().getDepartment() != null) {
                List<User> deans = userRepository.findByDepartmentIdAndRole(form.getStudent().getDepartment().getId(), Role.DEAN);
                if (!deans.isEmpty()) {
                    User dn = deans.get(0);
                    if (dn.getSignatureSpecimenUrl() != null && !dn.getSignatureSpecimenUrl().trim().isEmpty()) {
                        res.setDeanSignature(vn.edu.drl.backend.service.engine.ImageConversionUtils.ensureStandardWebImage(dn.getSignatureSpecimenUrl()));
                    }
                    if (res.getDeanName() == null || res.getDeanName().trim().isEmpty()) {
                        res.setDeanName(dn.getFullName());
                    }
                }
            }
            if (res.getDeanSignature() != null && res.getDeanSignature().trim().isEmpty()) {
                res.setDeanSignature(null);
            }
        }

        // Ensure student, class leader, and dean NEVER reuse the exact same signature image
        if (res.getClassSignature() != null && res.getStudentSignature() != null && res.getClassSignature().equals(res.getStudentSignature())) {
            res.setClassSignature(null);
        }
        if (res.getDeanSignature() != null && ((res.getStudentSignature() != null && res.getDeanSignature().equals(res.getStudentSignature())) ||
            (res.getClassSignature() != null && res.getDeanSignature().equals(res.getClassSignature())))) {
            res.setDeanSignature(null);
        }
        // If form is in SUBMITTED or DRAFT status, it has NOT been approved by Class Leader or Dean
        if (form.getStatus() == ScoreFormStatus.SUBMITTED || form.getStatus() == ScoreFormStatus.DRAFT) {
            res.setClassSignature(null);
            res.setDeanSignature(null);
        } else if (form.getStatus() == ScoreFormStatus.CLASS_APPROVED) {
            res.setDeanSignature(null);
        }

        List<ScoreFormDetail> details = scoreFormDetailRepository.findByScoreFormIdWithCriteria(form.getId());
        res.setDetails(details.stream()
            .sorted((d1, d2) -> {
                int o1 = (d1.getCriteria() != null && d1.getCriteria().getOrderIndex() != null) ? d1.getCriteria().getOrderIndex() : 9999;
                int o2 = (d2.getCriteria() != null && d2.getCriteria().getOrderIndex() != null) ? d2.getCriteria().getOrderIndex() : 9999;
                if (o1 != o2) return Integer.compare(o1, o2);
                String c1 = (d1.getCriteria() != null && d1.getCriteria().getCriteriaCode() != null) ? d1.getCriteria().getCriteriaCode() : "";
                String c2 = (d2.getCriteria() != null && d2.getCriteria().getCriteriaCode() != null) ? d2.getCriteria().getCriteriaCode() : "";
                return c1.compareTo(c2);
            })
            .map(d -> {
                WorkflowDetailResponse.WorkflowDetailItem item = new WorkflowDetailResponse.WorkflowDetailItem();
                item.setCriteriaId(d.getCriteria() != null ? d.getCriteria().getId() : null);
                item.setCriteriaCode(d.getCriteria() != null ? d.getCriteria().getCriteriaCode() : null);
                item.setTitle(d.getCriteria() != null ? d.getCriteria().getTitle() : "");
                item.setMaxScore(d.getCriteria() != null ? d.getCriteria().getMaxScore() : BigDecimal.ZERO);
                item.setRequiresProof(d.getCriteria() != null ? d.getCriteria().getRequiresProof() : false);
                item.setStudentScore(d.getStudentScore());
                item.setClassScore(d.getClassScore());
                item.setProofUrl(d.getProofUrl());
                item.setStudentNote(d.getNote());
                item.setClassNote(d.getNote());
                return item;
            }).collect(Collectors.toList()));

        if (auditLogRepository != null) {
            List<AuditLog> logs = auditLogRepository.findByScoreFormIdOrderByCreatedAtDesc(form.getId());
            res.setAuditLogs(logs.stream().map(a -> {
                vn.edu.drl.backend.dto.response.EditorFormResponse.AuditLogItem item =
                        new vn.edu.drl.backend.dto.response.EditorFormResponse.AuditLogItem();
                item.setAction(a.getAction());
                item.setActorName(a.getUser() != null ? a.getUser().getFullName() : "Hệ thống");
                item.setActorRole(a.getUser() != null && a.getUser().getRole() != null ? a.getUser().getRole().name() : null);
                item.setFromStatus(a.getFromStatus());
                item.setToStatus(a.getToStatus());
                item.setNote(a.getNote());
                item.setCreatedAt(a.getCreatedAt());
                return item;
            }).collect(Collectors.toList()));
        }

        return res;
    }

    @Override
    @Transactional
    public void saveClassReviewDraft(Long userId, Long formId, ClassApproveRequest request) {
        if (userId == null) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập"));
        if (user.getRole() != Role.CLASS_LEADER && user.getRole() != Role.ADMIN) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Yêu cầu vai trò Cán bộ lớp.");
        }
        ScoreForm form = scoreFormRepository.findById(formId).orElseThrow();
        assertCanAccessFormScope(user, form, true);
        if (Boolean.TRUE.equals(form.getIsLocked())) throw new RuntimeException("409 FORM_LOCKED");
        if (form.getStatus() != ScoreFormStatus.SUBMITTED) throw new RuntimeException("409 CONCURRENT_UPDATE: Phiếu đã được xử lý trước đó.");

        List<ScoreFormDetail> details = applyClassDetailUpdates(formId, request);
        String layoutJson = form.getFormVersion() != null ? form.getFormVersion().getTemplateLayoutJson() : null;
        BigDecimal classTotal = ScoreCalculationUtils.calculateClampedTotal(layoutJson, details, true);
        if (classTotal.compareTo(new BigDecimal("100")) > 0) throw new RuntimeException("ERR-025: Tổng điểm lớp vượt quá 100");
        form.setClassTotal(classTotal);
        scoreFormRepository.save(form);
    }

    private List<ScoreFormDetail> applyClassDetailUpdates(Long formId, ClassApproveRequest request) {
        List<ScoreFormDetail> details = scoreFormDetailRepository.findByScoreFormId(formId);
        Map<Long, ScoreFormDetail> detailMap = details.stream()
                .filter(d -> d.getCriteria() != null && d.getCriteria().getId() != null)
                .collect(Collectors.toMap(d -> d.getCriteria().getId(), Function.identity(), (a, b) -> a));
        Map<String, ScoreFormDetail> codeMap = details.stream()
                .filter(d -> d.getCriteria() != null && d.getCriteria().getCriteriaCode() != null)
                .collect(Collectors.toMap(d -> d.getCriteria().getCriteriaCode(), Function.identity(), (a, b) -> a));

        if (request != null && request.getDetails() != null) {
            for (ClassApproveRequest.DraftDetail d : request.getDetails()) {
                ScoreFormDetail dbDetail = null;
                if (d.getCriteriaId() != null) {
                    dbDetail = detailMap.get(d.getCriteriaId());
                }
                if (dbDetail == null && d.getCriteriaCode() != null) {
                    dbDetail = codeMap.get(d.getCriteriaCode());
                }
                if (dbDetail != null) {
                    if (d.getClassScore() != null) {
                        BigDecimal maxAllowed = dbDetail.getCriteria() != null ? dbDetail.getCriteria().getMaxScore() : new BigDecimal("100");
                        if (d.getClassScore().compareTo(BigDecimal.ZERO) < 0 || d.getClassScore().compareTo(maxAllowed) > 0) {
                            throw new RuntimeException("ERR-025: Điểm lớp chấm không được vượt quá " + maxAllowed);
                        }
                        dbDetail.setClassScore(d.getClassScore());
                    }
                    if (d.getNote() != null) {
                        dbDetail.setNote(d.getNote());
                    }
                    scoreFormDetailRepository.save(dbDetail);
                }
            }
        }
        return details;
    }

    @Transactional
    public void classApprove(Long userId, Long formId, ClassApproveRequest request, String ipAddress) {
        if (userId == null) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập");
        }
        User user = userRepository.findById(userId).orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập"));
        if (user.getRole() != Role.CLASS_LEADER && user.getRole() != Role.ADMIN) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Yêu cầu vai trò Cán bộ lớp.");
        }
        ScoreForm form = scoreFormRepository.findById(formId).orElseThrow();
        assertCanAccessFormScope(user, form, true);
        if (Boolean.TRUE.equals(form.getIsLocked())) throw new RuntimeException("409 FORM_LOCKED");
        if (form.getStatus() != ScoreFormStatus.SUBMITTED) {
            throw new RuntimeException("409 CONCURRENT_UPDATE: Phiếu đã được xử lý trước đó.");
        }

        if (user.getRole() != Role.ADMIN) {
            String comment = request != null && request.getNote() != null ? request.getNote().trim() : "";
            if (comment.length() < 10 || comment.length() > 1000) {
                throw new vn.edu.drl.backend.exception.BusinessException("ERR-026: Vui lòng nhập nhận xét đánh giá từ 10 đến 1.000 ký tự.");
            }
        }
        List<ScoreFormDetail> details = applyClassDetailUpdates(formId, request);
        BigDecimal classTotal = vn.edu.drl.backend.service.engine.ScoreCalculationEngine.calculateClampedTotal(
                form.getFormVersion(),
                details,
                d -> d.getClassScore() != null ? d.getClassScore() : (d.getStudentScore() != null ? d.getStudentScore() : BigDecimal.ZERO)
        );

        String studentSig = (form.getStudent() != null) ? form.getStudent().getSignatureSpecimenUrl() : null;
        String clSig = request != null ? request.getSignatureBase64() : null;
        if (clSig == null || clSig.trim().isEmpty() || clSig.startsWith("CLASS_LEADER") || (studentSig != null && clSig.equals(studentSig))) {
            clSig = user.getSignatureSpecimenUrl();
        }
        if (clSig != null && studentSig != null && clSig.equals(studentSig)) {
            clSig = null;
        }
        if (clSig != null && (clSig.trim().isEmpty() || clSig.startsWith("CLASS_LEADER"))) {
            clSig = null;
        }
        if (clSig == null || clSig.trim().isEmpty()) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-015: Bạn chưa đăng ký ảnh chữ ký. Vui lòng đăng ký tại \"Chữ ký của tôi\".");
        }
        clSig = vn.edu.drl.backend.service.engine.ImageConversionUtils.ensureStandardWebImage(clSig);
        if (user.getSignatureSpecimenUrl() == null || user.getSignatureSpecimenUrl().trim().isEmpty()) {
            user.setSignatureSpecimenUrl(clSig);
            user.setIsSignatureLocked(true);
            user.setSignatureRegisteredAt(java.time.Instant.now());
            userRepository.save(user);
        }

        form.setClassTotal(classTotal);
        String oldStatus = form.getStatus().name();
        form.setStatus(ScoreFormStatus.CLASS_APPROVED);
        scoreFormRepository.save(form);

        SignatureLog sigLog = new SignatureLog();
        sigLog.setScoreForm(form);
        sigLog.setSigner(user);
        sigLog.setSignerRole(user.getRole());
        sigLog.setSignatureImgUrl(clSig);
        sigLog.setSignOrder(vn.edu.drl.backend.enu.SignOrder.CLASS_LEADER.getValue());
        sigLog.setIpAddress(ipAddress);
        sigLog.setIsRevoked(false);
        signatureLogRepository.save(sigLog);

        auditService.log(formId, userId, "CLASS_APPROVE", oldStatus, "CLASS_APPROVED", request.getNote());

        if (form.getStudent().getDepartment() != null) {
            List<User> deans = userRepository.findByDepartmentIdAndRole(form.getStudent().getDepartment().getId(), Role.DEAN);
            for (User dean : deans) {
                notificationService.createNotification(dean.getId(), "Phiếu chờ duyệt cấp Khoa", "Phiếu của " + form.getStudent().getFullName() + " đã được Lớp thông qua.", NotificationType.SYSTEM, "/dean/batches");
            }
        }
        if (form.getStudent() != null) {
            notificationService.createNotification(
                form.getStudent().getId(),
                "Phiếu đã được Lớp thông qua",
                "Phiếu ĐRL của bạn đã được Cán bộ lớp thẩm định và chuyển duyệt lên Khoa.",
                NotificationType.SYSTEM,
                "/student/history"
            );
        }
    }

    @Transactional
    public void rejectForm(Long userId, Long formId, RejectRequest request) {
        User user = userRepository.findById(userId).orElseThrow();
        ScoreForm form = scoreFormRepository.findById(formId).orElseThrow();
        assertCanAccessFormScope(user, form, true);
        if (Boolean.TRUE.equals(form.getIsLocked())) throw new RuntimeException("409 FORM_LOCKED");

        String oldStatus = form.getStatus().name();
        if (form.getStatus() != ScoreFormStatus.SUBMITTED && form.getStatus() != ScoreFormStatus.CLASS_APPROVED) {
            throw new RuntimeException("422 INVALID_TRANSITION");
        }

        String reason = request.getEffectiveReason();
        if (reason == null || reason.trim().length() < 10 || reason.trim().length() > 1000) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-027: Lý do trả lại phải từ 10 đến 1.000 ký tự.");
        }
        reason = reason.trim();
        form.setStatus(ScoreFormStatus.REJECTED);
        form.setRejectReason(reason);
        scoreFormRepository.save(form);

        List<SignatureLog> logs = signatureLogRepository.findByScoreFormId(formId);
        for (SignatureLog log : logs) {
            log.setIsRevoked(true);
            signatureLogRepository.save(log);
        }

        auditService.log(formId, userId, "REJECT", oldStatus, "REJECTED", reason);
        
        notificationService.createNotification(
            form.getStudent().getId(), 
            "Phiếu rèn luyện bị trả lại", 
            "Cán bộ đánh giá đã trả lại phiếu của bạn. Lý do: " + reason, 
            NotificationType.SYSTEM, 
            "/student/compose/" + form.getId()
        );

        // Luồng 2.2: Gửi email cho Sinh viên chủ phiếu
        String levelTitle = (user.getRole() == Role.DEAN || "CLASS_APPROVED".equals(oldStatus))
                ? "Ban Chủ nhiệm Khoa"
                : "Cán bộ lớp";
        try {
            emailService.sendFormRejectedEmail(form, levelTitle, reason);
        } catch (Exception ignored) {}

        // Luồng 3.2: Nếu Khoa trả lại phiếu đã duyệt của Lớp, gửi email cho Cán bộ lớp rút kinh nghiệm
        if (user.getRole() == Role.DEAN || "CLASS_APPROVED".equals(oldStatus)) {
            if (form.getStudent() != null && form.getStudent().getClassEntity() != null) {
                Long clsId = form.getStudent().getClassEntity().getId();
                String className = form.getStudent().getClassEntity().getClassName();
                List<User> leaders = userRepository.findByClassEntityIdAndRole(clsId, Role.CLASS_LEADER);
                for (User leader : leaders) {
                    try {
                        emailService.sendClassLeaderFormRejectedNotice(
                                leader,
                                className,
                                form.getStudent().getFullName(),
                                form.getStudent().getUserCode(),
                                reason
                        );
                    } catch (Exception ignored) {}
                }
            }
        }
    }

    public DeanApproveBatchResponse deanApproveBatch(Long userId, DeanApproveBatchRequest request, String ipAddress) {
        if (userId == null) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Yêu cầu vai trò Trưởng Khoa (DEAN).");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Yêu cầu vai trò Trưởng Khoa (DEAN)."));
        if (user.getRole() != Role.DEAN) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Chỉ Trưởng Khoa (DEAN) mới được phép ký duyệt lô.");
        }
        if (request.getIds() != null && request.getIds().size() > 50) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-051: Lô vượt quá 50 phiếu. Vui lòng chia nhỏ lô.");
        }

        DeanApproveBatchResponse response = new DeanApproveBatchResponse();
        response.setTotal(request.getIds().size());
        List<DeanApproveBatchResponse.BatchResult> results = new ArrayList<>();
        int success = 0;
        int failed = 0;

        for (Long id : request.getIds()) {
            DeanApproveBatchResponse.BatchResult result = new DeanApproveBatchResponse.BatchResult();
            result.setScoreFormId(id);
            try {
                batchHelperService.processSingleForm(userId, id, request.getSignatureBase64(), ipAddress);
                result.setSuccess(true);
                success++;
            } catch (Exception e) {
                result.setSuccess(false);
                result.setErrorReason(e.getMessage());
                failed++;
            }
            results.add(result);
        }

        response.setSuccess(success);
        response.setFailed(failed);
        response.setResults(results);
        return response;
    }

    @Transactional(readOnly = true)
    public List<vn.edu.drl.backend.dto.response.DeanBatchResponse> getDeanBatches(Long userId) {
        if (userId == null) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Yêu cầu vai trò Trưởng Khoa (DEAN).");
        }
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User not found"));
        if (user.getRole() != Role.DEAN && user.getRole() != Role.ADMIN) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập danh sách lô duyệt cấp Khoa.");
        }
        Long deptId = user.getDepartment() != null ? user.getDepartment().getId() : null;

        List<ClassEntity> classes;
        if (user.getRole() == Role.ADMIN) {
            classes = classRepository.findAll();
        } else if (deptId == null) {
            return Collections.emptyList();
        } else {
            classes = classRepository.findByDepartmentId(deptId);
        }

        List<vn.edu.drl.backend.dto.response.DeanBatchResponse> batches = new ArrayList<>();
        List<Role> studentRoles = List.of(Role.STUDENT, Role.CLASS_LEADER);

        // Tối ưu hoá truy vấn GROUP BY trước vòng lặp (giảm từ 5*N queries xuống còn 3 queries tổng hợp)
        Map<Long, Long> classSizeMap = new HashMap<>();
        for (Object[] r : userRepository.countStudentsByClassGrouped(studentRoles)) {
            Long cId = ((Number) r[0]).longValue();
            Long count = ((Number) r[1]).longValue();
            classSizeMap.put(cId, count);
        }

        Map<Long, Map<ScoreFormStatus, Long>> classFormStatusMap = new HashMap<>();
        for (Object[] r : scoreFormRepository.countFormsByClassAndStatusGrouped()) {
            Long cId = ((Number) r[0]).longValue();
            ScoreFormStatus status = (ScoreFormStatus) r[1];
            Long count = ((Number) r[2]).longValue();
            classFormStatusMap.computeIfAbsent(cId, k -> new HashMap<>()).put(status, count);
        }

        Map<Long, String> classLeaderMap = new HashMap<>();
        for (User u : userRepository.findByRole(Role.CLASS_LEADER)) {
            if (u.getClassEntity() != null) {
                classLeaderMap.put(u.getClassEntity().getId(), u.getFullName());
            }
        }

        for (ClassEntity c : classes) {
            long size = classSizeMap.getOrDefault(c.getId(), 0L);
            Map<ScoreFormStatus, Long> statusCounts = classFormStatusMap.getOrDefault(c.getId(), Collections.emptyMap());
            long pending = statusCounts.getOrDefault(ScoreFormStatus.CLASS_APPROVED, 0L);
            long done = statusCounts.getOrDefault(ScoreFormStatus.DEAN_APPROVED, 0L);
            long submitted = statusCounts.getOrDefault(ScoreFormStatus.SUBMITTED, 0L);

            if (pending == 0 && done == 0) {
                continue;
            }

            String reviewer = classLeaderMap.getOrDefault(c.getId(), "Cán bộ lớp");

            String status;
            if (pending > 0 && done > 0) {
                status = "Hoàn tất một phần";
            } else if (pending > 0) {
                status = "Chưa ký";
            } else {
                status = "Hoàn tất";
            }

            batches.add(vn.edu.drl.backend.dto.response.DeanBatchResponse.builder()
                    .id(c.getId())
                    .classCode(c.getClassCode())
                    .className(c.getClassName())
                    .academicCohort(c.getAcademicCohort())
                    .size(size)
                    .pending(pending)
                    .done(done)
                    .submitted(submitted)
                    .reviewer(reviewer)
                    .status(status)
                    .build());
        }
        return batches;
    }

    @Transactional(readOnly = true)
    public List<WorkflowQueueItemResponse> getBatchForms(Long userId, String classIdStr, String statusFilter) {
        if (userId == null) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Yêu cầu vai trò Trưởng Khoa (DEAN).");
        }
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("User not found"));
        if (user.getRole() != Role.DEAN && user.getRole() != Role.ADMIN) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập danh sách phiếu duyệt cấp Khoa.");
        }
        Long deptId = user.getDepartment() != null ? user.getDepartment().getId() : null;

        List<ScoreForm> forms;
        if (user.getRole() == Role.DEAN && deptId == null) {
            return Collections.emptyList();
        }
        if ("all".equalsIgnoreCase(classIdStr)) {
            if (deptId != null && user.getRole() == Role.DEAN) {
                forms = scoreFormRepository.findByStudentDepartmentIdWithStudentAndClass(deptId);
                if (forms.isEmpty()) {
                    forms = scoreFormRepository.findByStudentDepartmentId(deptId);
                }
            } else {
                forms = scoreFormRepository.findAll();
            }
        } else {
            Long cId = null;
            try {
                cId = Long.parseLong(classIdStr);
            } catch (Exception ignored) {}

            ClassEntity targetClass = null;
            if (cId != null) {
                targetClass = classRepository.findById(cId).orElse(null);
            } else {
                targetClass = classRepository.findByClassCode(classIdStr).orElse(null);
            }

            if (targetClass == null) {
                forms = Collections.emptyList();
            } else {
                if (user.getRole() == Role.DEAN) {
                    Long classDeptId = targetClass.getDepartment() != null ? targetClass.getDepartment().getId() : null;
                    if (!deptId.equals(classDeptId)) {
                        throw new org.springframework.security.access.AccessDeniedException("ERR-006: Không có quyền truy cập lô lớp của khoa khác.");
                    }
                }
                forms = scoreFormRepository.findByStudentClassEntityIdWithStudentAndClass(targetClass.getId());
                if (forms.isEmpty()) {
                    forms = scoreFormRepository.findByStudentClassEntityId(targetClass.getId());
                }
            }
        }

        java.util.stream.Stream<ScoreForm> stream = forms.stream()
                .filter(f -> f.getStatus() == ScoreFormStatus.CLASS_APPROVED || f.getStatus() == ScoreFormStatus.DEAN_APPROVED);

        if ("PENDING".equalsIgnoreCase(statusFilter)) {
            stream = stream.filter(f -> f.getStatus() == ScoreFormStatus.CLASS_APPROVED);
        } else if ("APPROVED".equalsIgnoreCase(statusFilter) || "DONE".equalsIgnoreCase(statusFilter)) {
            stream = stream.filter(f -> f.getStatus() == ScoreFormStatus.DEAN_APPROVED);
        }

        return stream.map(f -> {
            WorkflowQueueItemResponse dto = new WorkflowQueueItemResponse();
            dto.setId(f.getId());
            dto.setStudentId(f.getStudent() != null ? f.getStudent().getId() : null);
            dto.setStudentCode(f.getStudent() != null ? f.getStudent().getUserCode() : "");
            dto.setStudentName(f.getStudent() != null ? f.getStudent().getFullName() : "Sinh viên");
            dto.setClassName(f.getStudent() != null && f.getStudent().getClassEntity() != null ? f.getStudent().getClassEntity().getClassName() : "");
            dto.setStatus(f.getStatus());
            dto.setStudentTotal(f.getStudentTotal());
            dto.setClassTotal(f.getClassTotal());
            dto.setSubmittedAt(f.getUpdatedAt() != null ? f.getUpdatedAt() : f.getCreatedAt());
            return dto;
        }).sorted((a, b) -> {
            if (a.getStatus() != b.getStatus()) {
                if (a.getStatus() == ScoreFormStatus.CLASS_APPROVED) return -1;
                if (b.getStatus() == ScoreFormStatus.CLASS_APPROVED) return 1;
            }
            String codeA = a.getStudentCode() != null ? a.getStudentCode() : "";
            String codeB = b.getStudentCode() != null ? b.getStudentCode() : "";
            return codeA.compareToIgnoreCase(codeB);
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> triggerClassLeaderReminders() {
        List<ClassEntity> classes = classRepository.findAll();
        int sentCount = 0;
        for (ClassEntity cls : classes) {
            List<ScoreForm> submittedForms = scoreFormRepository.findByStudentClassEntityIdAndStatus(cls.getId(), ScoreFormStatus.SUBMITTED);
            if (!submittedForms.isEmpty()) {
                List<String> studentNames = submittedForms.stream()
                        .map(f -> f.getStudent() != null ? f.getStudent().getFullName() + " (" + f.getStudent().getUserCode() + ")" : "Sinh viên")
                        .collect(Collectors.toList());
                List<User> leaders = userRepository.findByClassEntityIdAndRole(cls.getId(), Role.CLASS_LEADER);
                for (User leader : leaders) {
                    try {
                        emailService.sendClassLeaderDeadlineReminder(leader, cls.getClassName(), studentNames);
                        sentCount++;
                    } catch (Exception ignored) {}
                }
            }
        }
        return Map.of("sentCount", sentCount, "message", "Đã gửi email nhắc nhở hạn chót hoàn thành chấm điểm cấp Lớp (" + sentCount + " cán bộ lớp).");
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> triggerDeanReminders() {
        List<User> deans = userRepository.findAll().stream()
                .filter(u -> u.getRole() == Role.DEAN && u.getDepartment() != null)
                .collect(Collectors.toList());
        int sentCount = 0;
        for (User dean : deans) {
            List<ScoreForm> pending = scoreFormRepository.findByStudentDepartmentIdAndStatus(dean.getDepartment().getId(), ScoreFormStatus.CLASS_APPROVED);
            if (!pending.isEmpty()) {
                try {
                    emailService.sendDeanDeadlineReminder(dean, dean.getDepartment().getDeptName(), pending.size());
                    sentCount++;
                } catch (Exception ignored) {}
            }
        }
        return Map.of("sentCount", sentCount, "message", "Đã gửi email nhắc nhở hạn chót hoàn thành chấm điểm cấp Khoa (" + sentCount + " khoa/trưởng khoa).");
    }
}
