package vn.edu.drl.backend.service.impl;

import vn.edu.drl.backend.service.interfaces.*;

import vn.edu.drl.backend.service.interfaces.WorkflowBatchHelperService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.enu.NotificationType;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.engine.*;
import java.math.BigDecimal;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class WorkflowBatchHelperServiceImpl implements WorkflowBatchHelperService {
    private final ScoreFormRepository scoreFormRepository;
    private final ScoreFormDetailRepository scoreFormDetailRepository;
    private final UserRepository userRepository;
    private final SignatureLogRepository signatureLogRepository;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final PythonRenderClient renderClient;
    private final PdfSignatureEngine signatureEngine;
    private final PdfLockEngine lockEngine;
    private final PdfHashEngine hashEngine;
    private final StorageService storageService;
    private final PadesSignatureEngine padesSignatureEngine;
    private final vn.edu.drl.backend.service.interfaces.EmailService emailService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processSingleForm(Long userId, Long formId, String signatureBase64, String ipAddress) {
        if (userId == null) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Yêu cầu vai trò Trưởng Khoa (DEAN).");
        }
        User deanUser = userRepository.findById(userId)
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Yêu cầu vai trò Trưởng Khoa (DEAN)."));
        if (deanUser.getRole() != vn.edu.drl.backend.enu.Role.DEAN) {
            throw new org.springframework.security.access.AccessDeniedException("Không đủ quyền truy cập. Chỉ Trưởng Khoa (DEAN) mới được phép ký duyệt lô.");
        }

        ScoreForm form = scoreFormRepository.findById(formId).orElseThrow(() -> new RuntimeException("Form not found"));
        Long deanDeptId = deanUser.getDepartment() != null ? deanUser.getDepartment().getId() : null;
        Long studentDeptId = (form.getStudent() != null && form.getStudent().getDepartment() != null)
                ? form.getStudent().getDepartment().getId()
                : null;
        if (deanDeptId == null || !deanDeptId.equals(studentDeptId)) {
            throw new org.springframework.security.access.AccessDeniedException("ERR-006: Không có quyền ký duyệt phiếu của khoa khác.");
        }
        if (form.getIsLocked()) throw new RuntimeException("409 FORM_LOCKED");
        if (form.getStatus() != ScoreFormStatus.CLASS_APPROVED) throw new RuntimeException("422 INVALID_TRANSITION");

        List<ScoreFormDetail> details = scoreFormDetailRepository.findByScoreFormIdWithCriteria(formId);
        BigDecimal finalTotal = vn.edu.drl.backend.service.engine.ScoreCalculationEngine.calculateClampedTotal(
                form.getFormVersion(),
                details,
                d -> d.getClassScore() != null ? d.getClassScore() : (d.getStudentScore() != null ? d.getStudentScore() : BigDecimal.ZERO)
        );
        form.setFinalTotal(finalTotal);

        // 1. Render PDF
        Map<String, Object> data = new HashMap<>();
        data.put("studentName", form.getStudent().getFullName());
        data.put("studentCode", form.getStudent().getUserCode());
        data.put("className", form.getStudent().getClassEntity() != null ? form.getStudent().getClassEntity().getClassName() : "");
        data.put("totalScore", finalTotal);
        // Map more fields...
        byte[] pdfBytes = renderClient.renderPdfStrict(data);

        // 2. Insert signatures (chỉ lấy chữ ký chưa bị thu hồi)
        List<SignatureLog> sigLogs = signatureLogRepository.findByScoreFormId(formId);
        byte[] studentSignature = null;
        byte[] classLeaderSignature = null;
        for (SignatureLog log : sigLogs) {
            if (Boolean.TRUE.equals(log.getIsRevoked()) || log.getSignatureImgUrl() == null || log.getSignatureImgUrl().isBlank()) {
                continue;
            }
            if (log.getSignOrder() != null && log.getSignOrder() == 1) {
                try {
                    studentSignature = Base64.getDecoder().decode(log.getSignatureImgUrl().contains(",") ? log.getSignatureImgUrl().split(",")[1] : log.getSignatureImgUrl());
                } catch (Exception e) {
                    throw new vn.edu.drl.backend.exception.BusinessException("ERR-030: Lỗi giải mã chữ ký sinh viên: " + e.getMessage());
                }
            }
            if (log.getSignOrder() != null && log.getSignOrder() == 2) {
                try {
                    classLeaderSignature = Base64.getDecoder().decode(log.getSignatureImgUrl().contains(",") ? log.getSignatureImgUrl().split(",")[1] : log.getSignatureImgUrl());
                } catch (Exception e) {
                    throw new vn.edu.drl.backend.exception.BusinessException("ERR-030: Lỗi giải mã chữ ký cán bộ lớp: " + e.getMessage());
                }
            }
        }
        
        if (studentSignature != null) {
            pdfBytes = signatureEngine.insertSignatureByMarker(
                pdfBytes,
                studentSignature,
                "[[SIG_STUDENT]]",
                new String[]{"{{ sig_student_image }}", "[SIG_STUDENT]"},
                100, 100
            );
        }
        if (classLeaderSignature != null) {
            pdfBytes = signatureEngine.insertSignatureByMarker(
                pdfBytes,
                classLeaderSignature,
                "[[SIG_CLASS]]",
                new String[]{"[[SIG_LEADER]]", "{{ sig_leader_image }}", "[SIG_CLASS]", "[SIG_LEADER]"},
                300, 100
            );
        }

        String deanSigImg = deanUser != null ? deanUser.getSignatureSpecimenUrl() : null;
        if (deanSigImg == null || deanSigImg.trim().isEmpty()) {
            deanSigImg = signatureBase64;
        }
        String studentSig = (form.getStudent() != null) ? form.getStudent().getSignatureSpecimenUrl() : null;
        if (deanSigImg != null && studentSig != null && deanSigImg.equals(studentSig)) {
            deanSigImg = null;
        }
        if (deanSigImg != null && (deanSigImg.trim().isEmpty() || deanSigImg.startsWith("DEAN"))) {
            deanSigImg = null;
        }
        if (deanSigImg != null) {
            deanSigImg = vn.edu.drl.backend.service.engine.ImageConversionUtils.ensureStandardWebImage(deanSigImg);
            if (deanUser != null && (deanUser.getSignatureSpecimenUrl() == null || deanUser.getSignatureSpecimenUrl().trim().isEmpty())) {
                deanUser.setSignatureSpecimenUrl(deanSigImg);
                deanUser.setIsSignatureLocked(false);
                deanUser.setSignatureRegisteredAt(java.time.Instant.now());
                userRepository.save(deanUser);
            }
        }

        byte[] deanSignature = null;
        try {
            if (deanSigImg != null) {
                deanSignature = Base64.getDecoder().decode(deanSigImg.contains(",") ? deanSigImg.split(",")[1] : deanSigImg);
                pdfBytes = signatureEngine.insertSignatureByMarker(
                    pdfBytes,
                    deanSignature,
                    "[[SIG_DEAN]]",
                    new String[]{"[[SIG_FACULTY]]", "{{ sig_dean_image }}", "[SIG_DEAN]"},
                    500, 100
                );
            }
        } catch (Exception e) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-030: Lỗi giải mã/chèn ảnh chữ ký Trưởng khoa: " + e.getMessage());
        }

        // 3. Đóng dấu số PAdES chuẩn quốc tế (Lớp 2: Mật mã PKCS#7 / Adobe Acrobat Mộc Xanh) & Khóa tài liệu
        try {
            pdfBytes = padesSignatureEngine.signPdf(
                pdfBytes,
                "Chứng nhận kết quả Điểm Rèn Luyện: " + form.getStudent().getFullName() + " (" + finalTotal + " điểm)",
                "Trường Đại học Việt Nhật (VJU) - ĐHQGHN",
                "Trường Đại học Việt Nhật - " + (deanUser != null ? deanUser.getFullName() : "Trưởng Khoa")
            );
            pdfBytes = lockEngine.lockPdf(pdfBytes);
        } catch (Exception e) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-030: Lỗi ký số PAdES / khóa PDF: " + e.getMessage());
        }

        // 4. Hash PDF toàn vẹn (Lớp tra cứu Portal & Quét mã QR)
        String hash = hashEngine.hashPdf(pdfBytes);

        // 5. Upload to MinIO
        String objectKey;
        try {
            objectKey = storageService.uploadBytes(pdfBytes, "signed-pdfs", "application/pdf");
        } catch (Exception e) {
            throw new RuntimeException("ERR-030: Không thể lưu PDF lên MinIO: " + e.getMessage(), e);
        }

        // 6. Update DB
        String oldStatus = form.getStatus().name();
        form.setStatus(ScoreFormStatus.DEAN_APPROVED);
        form.setIsLocked(true);
        form.setPdfFileUrl(objectKey);
        form.setPdfHashSha256(hash);
        scoreFormRepository.save(form);

        SignatureLog sigLog = new SignatureLog();
        sigLog.setScoreForm(form);
        sigLog.setSigner(deanUser != null ? deanUser : userRepository.getReferenceById(userId));
        if (deanUser != null) {
            sigLog.setSignerRole(deanUser.getRole());
        }
        sigLog.setSignatureImgUrl(deanSigImg);
        sigLog.setSignOrder(vn.edu.drl.backend.enu.SignOrder.DEAN.getValue());
        sigLog.setIpAddress(ipAddress);
        sigLog.setIsRevoked(false);
        signatureLogRepository.save(sigLog);

        notificationService.createNotification(
            form.getStudent().getId(), 
            "Phiếu ĐRL đã được phê duyệt", 
            "Phiếu ĐRL của bạn đã được Ban Chủ nhiệm Khoa phê duyệt và hoàn tất ký số.", 
            NotificationType.SYSTEM, 
            "/student/history"
        );

        // Luồng 2.3: Công bố kết quả chính thức và đính kèm tệp PDF chính thức đã ký 3 cấp (DocMDP P=1)
        try {
            emailService.sendOfficialResultEmail(form, pdfBytes, hash);
        } catch (Exception ex) {
            // Non-blocking
        }
    }
}
