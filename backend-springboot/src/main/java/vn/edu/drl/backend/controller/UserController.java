package vn.edu.drl.backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.Wrapper.ApiResponse;
import vn.edu.drl.backend.dto.request.UserRequest;
import vn.edu.drl.backend.dto.response.UserResponse;
import vn.edu.drl.backend.security.SecurityUtils;
import vn.edu.drl.backend.service.interfaces.UserService;
import jakarta.validation.Valid;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/v1/directory/users", "/api/v1/users"})
@RequiredArgsConstructor
public class UserController {
    private final UserService service;
    
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<UserResponse>> getAll(@RequestParam(required = false) Long deptId,
                                                  @RequestParam(required = false) Long classId,
                                                  @RequestParam(required = false) String cohort,
                                                  @RequestParam(required = false) String role) {
        return ApiResponse.success(service.findUsers(deptId, classId, cohort, role));
    }
    
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserResponse> create(@Valid @RequestBody UserRequest req) {
        return ApiResponse.success(service.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserResponse> update(@PathVariable Long id, @Valid @RequestBody UserRequest req) {
        return ApiResponse.success(service.update(id, req));
    }

    @PutMapping("/{id}/toggle-status")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserResponse> toggleStatus(@PathVariable Long id) {
        return ApiResponse.success(service.toggleStatus(id));
    }

    @PutMapping("/{id}/grant-signature-change")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UserResponse> grantSignatureChange(@PathVariable Long id) {
        return ApiResponse.success(service.grantSignatureChange(id));
    }
    
    @GetMapping("/template-excel")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] data = service.generateExcelTemplate();
        return ResponseEntity.ok()
            .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=user_import_template.xlsx")
            .body(data);
    }
    
    @PostMapping("/import")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<?> importExcel(@RequestParam("file") MultipartFile file, 
                                      @RequestParam(defaultValue = "true") boolean preview) {
        return ApiResponse.success(service.importFromExcel(file, preview));
    }
    
    @GetMapping("/export")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<byte[]> exportExcel(@RequestParam(required = false) Long deptId,
                                              @RequestParam(required = false) Long classId,
                                              @RequestParam(required = false) String cohort,
                                              @RequestParam(required = false) String role) {
        byte[] data = service.exportToExcel(deptId, classId, cohort, role);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=users_export.xlsx")
            .body(data);
    }

    @PostMapping("/signature")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> updateSignature(@RequestBody Map<String, String> body) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        String rawSignature = body.get("rawSignature");
        if (rawSignature != null && !rawSignature.trim().isEmpty()) {
            service.validateSignatureNotDuplicate(currentUserId, rawSignature);
        }
        return ApiResponse.success(service.updateSignature(currentUserId, body.get("signature")));
    }

    @PostMapping("/signature/check")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> checkSignature(@RequestBody Map<String, String> body) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        String rawSignature = body.get("rawSignature");
        if (rawSignature != null && !rawSignature.trim().isEmpty()) {
            service.validateSignatureNotDuplicate(currentUserId, rawSignature);
        }
        service.validateSignatureNotDuplicate(currentUserId, body.get("signature"));
        return ApiResponse.success(Map.of("valid", true));
    }

    @GetMapping("/signature/history")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<vn.edu.drl.backend.model.SignatureHistory>> getSignatureHistory() {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        return ApiResponse.success(service.getSignatureHistory(currentUserId));
    }

    @PostMapping("/{id}/signature")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> adminUploadSignature(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ApiResponse.success(service.updateSignature(id, body != null ? body.get("signature") : null));
    }
}
