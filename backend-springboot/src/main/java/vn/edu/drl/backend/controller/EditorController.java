package vn.edu.drl.backend.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.Wrapper.ApiResponse;
import vn.edu.drl.backend.dto.request.SaveDraftRequest;
import vn.edu.drl.backend.dto.request.SubmitFormRequest;
import vn.edu.drl.backend.dto.response.EditorFormResponse;
import vn.edu.drl.backend.security.SecurityUtils;
import vn.edu.drl.backend.service.interfaces.EditorService;
import vn.edu.drl.backend.service.interfaces.StorageService;

@RestController
@RequestMapping("/api/v1/editor")
@RequiredArgsConstructor
public class EditorController {
    private final EditorService editorService;
    private final StorageService storageService;

    @GetMapping("/my-form")
    @PreAuthorize("hasAnyRole('STUDENT', 'CLASS_LEADER')")
    public ApiResponse<EditorFormResponse> getMyForm(@RequestParam Long semesterId) {
        Long userId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(editorService.getMyForm(userId, semesterId));
    }

    @GetMapping("/form/{id}")
    @PreAuthorize("hasAnyRole('STUDENT', 'CLASS_LEADER')")
    public ApiResponse<EditorFormResponse> getMyFormById(@PathVariable Long id) {
        Long userId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(editorService.getMyFormById(userId, id));
    }

    @GetMapping("/history")
    @PreAuthorize("hasAnyRole('STUDENT', 'CLASS_LEADER')")
    public ApiResponse<java.util.List<vn.edu.drl.backend.dto.response.StudentHistoryResponse>> getMyHistory() {
        Long userId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(editorService.getMyHistory(userId));
    }

    @PostMapping("/save-draft")
    @PreAuthorize("hasAnyRole('STUDENT', 'CLASS_LEADER')")
    public ApiResponse<Void> saveDraft(@RequestBody SaveDraftRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        editorService.saveDraft(userId, request);
        return ApiResponse.success(null);
    }

    @PostMapping("/upload-proof")
    @PreAuthorize("hasAnyRole('STUDENT', 'CLASS_LEADER')")
    public ApiResponse<String> uploadProof(@RequestParam Long semesterId, @RequestParam("file") MultipartFile file) throws Exception {
        Long userId = SecurityUtils.getCurrentUserId();
        String objectKey = editorService.uploadProof(userId, semesterId, file);
        return ApiResponse.success("/api/v1/editor/proofs/" + objectKey);
    }

    @GetMapping("/proofs/{filename:.+}")
    public ResponseEntity<byte[]> getProofFile(@PathVariable String filename) {
        try {
            String decodedName = java.net.URLDecoder.decode(filename, java.nio.charset.StandardCharsets.UTF_8);
            byte[] bytes = null;
            try {
                bytes = storageService.getFileBytes("proofs", decodedName);
            } catch (Exception notDecoded) {
                bytes = storageService.getFileBytes("proofs", filename);
            }
            if (bytes == null || bytes.length == 0) {
                java.nio.file.Path localFile = java.nio.file.Paths.get("/tmp/drl-storage/proofs").resolve(filename);
                if (java.nio.file.Files.exists(localFile)) {
                    bytes = java.nio.file.Files.readAllBytes(localFile);
                } else {
                    java.nio.file.Path decodedLocal = java.nio.file.Paths.get("/tmp/drl-storage/proofs").resolve(decodedName);
                    if (java.nio.file.Files.exists(decodedLocal)) {
                        bytes = java.nio.file.Files.readAllBytes(decodedLocal);
                    }
                }
            }
            if (bytes == null || bytes.length == 0) {
                return ResponseEntity.notFound().build();
            }
            String contentType = "application/octet-stream";
            String lower = decodedName.toLowerCase();
            if (lower.endsWith(".pdf") || (bytes.length > 4 && bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46)) {
                contentType = "application/pdf";
            } else if (lower.endsWith(".png") || (bytes.length > 4 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47)) {
                contentType = "image/png";
            } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || (bytes.length > 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8)) {
                contentType = "image/jpeg";
            } else if (lower.endsWith(".webp")) {
                contentType = "image/webp";
            } else if (lower.endsWith(".xlsx")) {
                contentType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            } else if (lower.endsWith(".xls")) {
                contentType = "application/vnd.ms-excel";
            } else if (lower.endsWith(".docx")) {
                contentType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            } else if (lower.endsWith(".doc")) {
                contentType = "application/msword";
            }
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + java.net.URLEncoder.encode(decodedName, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20") + "\"")
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(bytes);
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/submit-and-sign")
    @PreAuthorize("hasAnyRole('STUDENT', 'CLASS_LEADER')")
    public ApiResponse<Void> submitAndSign(@Valid @RequestBody SubmitFormRequest request, HttpServletRequest httpRequest) {
        Long userId = SecurityUtils.getCurrentUserId();
        String ipAddress = httpRequest.getRemoteAddr();
        editorService.submitAndSign(userId, request, ipAddress);
        return ApiResponse.success(null);
    }

    @DeleteMapping("/cancel-draft")
    @PreAuthorize("hasAnyRole('STUDENT', 'CLASS_LEADER')")
    public ApiResponse<Void> cancelDraft(@RequestParam Long semesterId) {
        Long userId = SecurityUtils.getCurrentUserId();
        editorService.cancelDraft(userId, semesterId);
        return ApiResponse.success(null);
    }

    @PostMapping(value = "/preview-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('STUDENT', 'CLASS_LEADER')")
    public ResponseEntity<byte[]> previewPdf(@RequestBody java.util.Map<String, Object> body) {
        Long userId = SecurityUtils.getCurrentUserId();
        Long semesterId = body.get("semesterId") != null ? Long.valueOf(String.valueOf(body.get("semesterId"))) : null;
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> scores = body.get("scores") instanceof java.util.Map
                ? (java.util.Map<String, Object>) body.get("scores")
                : java.util.Collections.emptyMap();
        java.math.BigDecimal studentTotal = body.get("studentTotal") != null
                ? new java.math.BigDecimal(String.valueOf(body.get("studentTotal")))
                : java.math.BigDecimal.ZERO;

        byte[] pdfBytes = editorService.renderPreviewPdf(userId, semesterId, scores, studentTotal);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"preview.pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes);
    }
}
