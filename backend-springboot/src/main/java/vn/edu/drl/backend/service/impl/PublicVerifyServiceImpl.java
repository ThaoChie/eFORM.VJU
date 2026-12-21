package vn.edu.drl.backend.service.impl;

import vn.edu.drl.backend.service.interfaces.*;

import vn.edu.drl.backend.service.interfaces.PublicVerifyService;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dao.SignatureLogRepository;
import vn.edu.drl.backend.dto.response.PublicVerifyResponse;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.ScoreForm;
import vn.edu.drl.backend.model.SignatureLog;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.engine.PdfHashEngine;

import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
public class PublicVerifyServiceImpl implements PublicVerifyService {

    private final ScoreFormRepository scoreFormRepository;
    private final PdfHashEngine hashEngine;

    @Autowired(required = false)
    private SignatureLogRepository signatureLogRepository;

    public PublicVerifyResponse getVerifyInfo(Long scoreFormId) {
        ScoreForm form = scoreFormRepository.findById(scoreFormId)
                .orElseThrow(() -> new NoSuchElementException("ERR-048: Không tìm thấy phiếu tương ứng trên hệ thống."));

        if (form.getStatus() != ScoreFormStatus.DEAN_APPROVED) {
            throw new RuntimeException("Form is not yet approved");
        }

        PublicVerifyResponse res = new PublicVerifyResponse();
        res.setScoreFormId(form.getId());
        res.setStatus(form.getStatus().name());
        res.setApprovedAt(form.getUpdatedAt() != null ? form.getUpdatedAt() : form.getCreatedAt());
        res.setHash(form.getPdfHashSha256());

        User student = form.getStudent();
        if (student != null) {
            res.setStudentName(student.getFullName());
            String code = student.getUserCode();
            if (code != null && code.length() > 3) {
                code = code.substring(0, 3) + "****";
            }
            res.setStudentCodeMasked(code);
            if (student.getClassEntity() != null) {
                res.setClassName(student.getClassEntity().getClassName() != null
                        ? student.getClassEntity().getClassName()
                        : student.getClassEntity().getClassCode());
            }
            if (student.getDepartment() != null) {
                res.setFacultyName(student.getDepartment().getDeptName());
            }
        }
        if (form.getSemester() != null) {
            res.setSemesterName(form.getSemester().getSemesterName());
            res.setAcademicYear(form.getSemester().getAcademicYear());
        }

        if (signatureLogRepository != null) {
            List<SignatureLog> logs = signatureLogRepository.findByScoreFormId(scoreFormId);
            if (logs != null) {
                List<PublicVerifyResponse.SignerInfo> signers = logs.stream()
                        .filter(l -> !Boolean.TRUE.equals(l.getIsRevoked()))
                        .sorted(Comparator.comparingInt(l -> l.getSignOrder() != null ? l.getSignOrder() : 99))
                        .map(l -> new PublicVerifyResponse.SignerInfo(
                                l.getSignerRole() != null ? l.getSignerRole().name() : null,
                                l.getSigner() != null ? l.getSigner().getFullName() : null,
                                l.getSignedAt(),
                                l.getSignOrder()
                        ))
                        .toList();
                res.setSigners(signers);
            }
        }

        res.setDigitalSignatureType("PAdES (ETSI/Adobe PKCS#7 Detached) & SHA-256");
        res.setCertificateIssuer("Trường Đại học Việt Nhật (VJU) - ĐHQGHN");
        res.setIsPadesCertified(true);

        return res;
    }

    public boolean checkPdf(Long scoreFormId, MultipartFile file) throws Exception {
        ScoreForm form = scoreFormRepository.findById(scoreFormId)
                .orElseThrow(() -> new NoSuchElementException("ERR-048: Không tìm thấy phiếu tương ứng trên hệ thống."));

        if (form.getStatus() != ScoreFormStatus.DEAN_APPROVED || form.getPdfHashSha256() == null) {
            return false;
        }

        String computedHash = hashEngine.hashPdf(file.getBytes());
        return form.getPdfHashSha256().equals(computedHash);
    }
}
