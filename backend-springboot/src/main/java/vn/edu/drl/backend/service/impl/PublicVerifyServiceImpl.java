package vn.edu.drl.backend.service.impl;

import vn.edu.drl.backend.service.interfaces.*;

import vn.edu.drl.backend.service.interfaces.PublicVerifyService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dto.response.PublicVerifyResponse;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.exception.BusinessException;
import vn.edu.drl.backend.model.ScoreForm;
import vn.edu.drl.backend.service.engine.PdfHashEngine;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PublicVerifyServiceImpl implements PublicVerifyService {

    private final ScoreFormRepository scoreFormRepository;
    private final PdfHashEngine hashEngine;

    public PublicVerifyResponse getVerifyInfo(Long scoreFormId) {
        ScoreForm form = scoreFormRepository.findById(scoreFormId)
                .orElseThrow(() -> new NoSuchElementException("ERR-048: Không tìm thấy phiếu tương ứng trên hệ thống."));

        PublicVerifyResponse res = new PublicVerifyResponse();
        res.setStatus(form.getStatus().name());

        // Mask student code for privacy
        String code = form.getStudent() != null ? form.getStudent().getUserCode() : null;
        if (code != null && code.length() > 3) {
            code = code.substring(0, 3) + "****";
        }
        res.setStudentCodeMasked(code);

        if (form.getStatus() != ScoreFormStatus.DEAN_APPROVED) {
            res.setApprovedAt(null);
            res.setHash(null);
            res.setDigitalSignatureType(null);
            res.setCertificateIssuer("Trường Đại học Việt Nhật (VJU) - ĐHQGHN");
            res.setIsPadesCertified(false);
            return res;
        }

        res.setApprovedAt(form.getUpdatedAt() != null ? form.getUpdatedAt() : form.getCreatedAt());
        res.setHash(form.getPdfHashSha256());
        res.setDigitalSignatureType("PAdES (ETSI/Adobe PKCS#7 Detached) & SHA-256");
        res.setCertificateIssuer("Trường Đại học Việt Nhật (VJU) - ĐHQGHN");
        res.setIsPadesCertified(true);

        return res;
    }

    private byte[] validateAndReadPdfBytes(MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("ERR-045: Vui lòng đính kèm tệp PDF cần kiểm tra.");
        }
        byte[] bytes = file.getBytes();
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";
        boolean hasPdfMagic = bytes.length >= 4
                && bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46; // %PDF
        boolean validMeta = filename.endsWith(".pdf") || contentType.equals("application/pdf");
        if (!hasPdfMagic || !validMeta) {
            throw new BusinessException("ERR-045: Chỉ chấp nhận tệp định dạng PDF hợp lệ.");
        }
        return bytes;
    }

    public boolean checkPdf(Long scoreFormId, MultipartFile file) throws Exception {
        byte[] bytes = validateAndReadPdfBytes(file);
        ScoreForm form = scoreFormRepository.findById(scoreFormId)
                .orElseThrow(() -> new NoSuchElementException("ERR-048: Không tìm thấy phiếu tương ứng trên hệ thống."));

        if (form.getStatus() != ScoreFormStatus.DEAN_APPROVED || form.getPdfHashSha256() == null) {
            return false;
        }

        String computedHash = hashEngine.hashPdf(bytes);
        return form.getPdfHashSha256().equals(computedHash);
    }

    public Map<String, Object> checkPdfDetailed(Long scoreFormId, MultipartFile file) throws Exception {
        byte[] bytes = validateAndReadPdfBytes(file);
        ScoreForm form = scoreFormRepository.findById(scoreFormId)
                .orElseThrow(() -> new NoSuchElementException("ERR-048: Không tìm thấy phiếu tương ứng trên hệ thống."));

        String computedHash = hashEngine.hashPdf(bytes);
        boolean match = form.getStatus() == ScoreFormStatus.DEAN_APPROVED
                && form.getPdfHashSha256() != null
                && form.getPdfHashSha256().equals(computedHash);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", match);
        result.put("result", match ? "Khớp" : "Không khớp");
        result.put("uploadedHash", computedHash);
        result.put("scoreFormId", scoreFormId);
        return result;
    }

    public Map<String, Object> checkPdfStandalone(MultipartFile file) throws Exception {
        byte[] bytes = validateAndReadPdfBytes(file);
        String computedHash = hashEngine.hashPdf(bytes);
        Optional<ScoreForm> matchedFormOpt = scoreFormRepository.findByPdfHashSha256(computedHash)
                .filter(f -> f.getStatus() == ScoreFormStatus.DEAN_APPROVED);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("valid", matchedFormOpt.isPresent());
        result.put("result", matchedFormOpt.isPresent() ? "Khớp" : "Không khớp");
        result.put("uploadedHash", computedHash);
        if (matchedFormOpt.isPresent()) {
            ScoreForm matched = matchedFormOpt.get();
            result.put("scoreFormId", matched.getId());
            String code = matched.getStudent() != null ? matched.getStudent().getUserCode() : null;
            if (code != null && code.length() > 3) {
                code = code.substring(0, 3) + "****";
            }
            result.put("studentCodeMasked", code);
            result.put("approvedAt", matched.getUpdatedAt() != null ? matched.getUpdatedAt() : matched.getCreatedAt());
        }
        return result;
    }
}
