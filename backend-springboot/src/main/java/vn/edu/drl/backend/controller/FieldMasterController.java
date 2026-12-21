package vn.edu.drl.backend.controller;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.drl.backend.Wrapper.ApiResponse;
import vn.edu.drl.backend.Wrapper.PageWrapper;
import vn.edu.drl.backend.dto.request.FieldMasterRequest;
import vn.edu.drl.backend.dto.response.FieldMasterHistoryResponse;
import vn.edu.drl.backend.dto.response.FieldMasterResponse;
import vn.edu.drl.backend.service.interfaces.FieldMasterService;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@RestController
@RequestMapping("/api/v1/fields")
@RequiredArgsConstructor
public class FieldMasterController {

    private final FieldMasterService fieldMasterService;

    @GetMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    public ApiResponse<PageWrapper<FieldMasterResponse>> getFields(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String dataType,
            @RequestParam(required = false) String status) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "id"));
        boolean hasFilters = (keyword != null && !keyword.trim().isEmpty())
                || (category != null && !category.trim().isEmpty())
                || (dataType != null && !dataType.trim().isEmpty())
                || (status != null && !status.trim().isEmpty());
        Page<FieldMasterResponse> pageResult = hasFilters
                ? fieldMasterService.searchFields(keyword, category, dataType, status, pageable)
                : fieldMasterService.getAllFields(pageable);
        return ApiResponse.success(new PageWrapper<>(pageResult));
    }

    @GetMapping("/categories")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ApiResponse<List<String>> getCategories() {
        return ApiResponse.success(fieldMasterService.getCategories());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<FieldMasterResponse>> getFieldById(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ApiResponse.success(fieldMasterService.getFieldById(id)));
        } catch (RuntimeException ex) {
            if ("NOT_FOUND".equals(ex.getMessage())) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error("NOT_FOUND", "Không tìm thấy trường thông tin."));
            }
            throw ex;
        }
    }

    @GetMapping("/{id}/versions")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ApiResponse<List<FieldMasterHistoryResponse>> getFieldVersions(@PathVariable Long id) {
        return ApiResponse.success(fieldMasterService.getFieldHistories(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ADMIN')")
    public ApiResponse<FieldMasterResponse> createField(@Valid @RequestBody FieldMasterRequest request) {
        return ApiResponse.success(fieldMasterService.createField(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<FieldMasterResponse>> updateField(
            @PathVariable Long id, 
            @Valid @RequestBody FieldMasterRequest request) {
        try {
            return ResponseEntity.ok(ApiResponse.success(fieldMasterService.updateField(id, request)));
        } catch (RuntimeException ex) {
            String msg = ex.getMessage() != null ? ex.getMessage() : "Lỗi cập nhật trường thông tin.";
            if (msg.startsWith("VALIDATION_ERROR")) {
                return ResponseEntity.badRequest().body(ApiResponse.error("VALIDATION_ERROR", msg.replace("VALIDATION_ERROR:", "").trim()));
            }
            if (msg.startsWith("FORM_LOCKED")) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.CONFLICT)
                        .body(ApiResponse.error("FORM_LOCKED", "Không thể sửa mã trường đã được sử dụng trong biểu mẫu."));
            }
            if (msg.startsWith("DUPLICATE")) {
                return ResponseEntity.badRequest().body(ApiResponse.error("DUPLICATE", "Mã trường thông tin đã tồn tại trong hệ thống."));
            }
            if (msg.startsWith("NOT_FOUND")) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error("NOT_FOUND", "Không tìm thấy trường thông tin."));
            }
            throw ex;
        }
    }

    @RequestMapping(value = "/{id}/toggle-status", method = {RequestMethod.PATCH, RequestMethod.PUT})
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<ApiResponse<FieldMasterResponse>> toggleStatus(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ApiResponse.success(fieldMasterService.toggleStatus(id)));
        } catch (RuntimeException ex) {
            if ("NOT_FOUND".equals(ex.getMessage())) {
                return ResponseEntity.status(org.springframework.http.HttpStatus.NOT_FOUND)
                        .body(ApiResponse.error("NOT_FOUND", "Không tìm thấy trường thông tin."));
            }
            throw ex;
        }
    }

    @GetMapping("/template-excel")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<byte[]> downloadTemplate() {
        byte[] data = fieldMasterService.generateExcelTemplate();
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=fields_template.xlsx")
            .body(data);
    }

    @PostMapping("/import")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ApiResponse<?> importExcel(@RequestParam("file") MultipartFile file,
                                      @RequestParam(defaultValue = "true") boolean preview) {
        return ApiResponse.success(fieldMasterService.importFromExcel(file, preview));
    }
}
