package vn.edu.drl.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.edu.drl.backend.Wrapper.ApiResponse;
import vn.edu.drl.backend.Wrapper.PageWrapper;
import vn.edu.drl.backend.dto.request.EvaluationPeriodRequest;
import vn.edu.drl.backend.dto.request.ExtendDeadlineRequest;
import vn.edu.drl.backend.dto.response.EvaluationPeriodFormOptionsResponse;
import vn.edu.drl.backend.dto.response.EvaluationPeriodResponse;
import vn.edu.drl.backend.enu.EvaluationPeriodStatus;
import vn.edu.drl.backend.security.SecurityUtils;
import vn.edu.drl.backend.service.interfaces.EvaluationPeriodService;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class EvaluationPeriodController {

    private final EvaluationPeriodService evaluationPeriodService;

    // Admin endpoints (UC018)
    @GetMapping("/api/v1/admin/evaluation-periods")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<?> searchPeriods(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long semesterId,
            @RequestParam(required = false) EvaluationPeriodStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        if (page != null || size != null) {
            int p = page != null ? Math.max(page, 0) : 0;
            int s = (size != null && size > 0) ? size : 10;
            return ApiResponse.success(evaluationPeriodService.searchPeriodsPaged(keyword, semesterId, status, p, s));
        }
        return ApiResponse.success(evaluationPeriodService.searchPeriods(keyword, semesterId, status));
    }

    @GetMapping("/api/v1/admin/evaluation-periods/form-options")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EvaluationPeriodFormOptionsResponse> getFormOptions() {
        return ApiResponse.success(evaluationPeriodService.getFormOptions());
    }

    @GetMapping("/api/v1/admin/evaluation-periods/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EvaluationPeriodResponse> getPeriodById(@PathVariable Long id) {
        return ApiResponse.success(evaluationPeriodService.getPeriodById(id));
    }

    @PostMapping("/api/v1/admin/evaluation-periods")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EvaluationPeriodResponse> createPeriod(@Valid @RequestBody EvaluationPeriodRequest request) {
        Long adminUserId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(evaluationPeriodService.createPeriod(adminUserId, request));
    }

    @PutMapping("/api/v1/admin/evaluation-periods/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EvaluationPeriodResponse> updatePeriod(
            @PathVariable Long id,
            @Valid @RequestBody EvaluationPeriodRequest request
    ) {
        Long adminUserId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(evaluationPeriodService.updatePeriod(adminUserId, id, request));
    }

    @DeleteMapping("/api/v1/admin/evaluation-periods/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> deletePeriod(@PathVariable Long id) {
        Long adminUserId = SecurityUtils.getCurrentUserId();
        evaluationPeriodService.deletePeriod(adminUserId, id);
        return ApiResponse.success(null);
    }

    @PostMapping("/api/v1/admin/evaluation-periods/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EvaluationPeriodResponse> deactivatePeriod(@PathVariable Long id) {
        Long adminUserId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(evaluationPeriodService.deactivatePeriod(adminUserId, id));
    }

    @PostMapping("/api/v1/admin/evaluation-periods/{id}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EvaluationPeriodResponse> activatePeriod(@PathVariable Long id) {
        Long adminUserId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(evaluationPeriodService.activatePeriod(adminUserId, id));
    }

    @PostMapping("/api/v1/admin/evaluation-periods/{id}/open")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EvaluationPeriodResponse> openPeriod(@PathVariable Long id) {
        Long adminUserId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(evaluationPeriodService.openPeriod(adminUserId, id));
    }

    @PostMapping("/api/v1/admin/evaluation-periods/{id}/extend")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EvaluationPeriodResponse> extendDeadline(
            @PathVariable Long id,
            @Valid @RequestBody ExtendDeadlineRequest request
    ) {
        Long adminUserId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(evaluationPeriodService.extendDeadline(adminUserId, id, request));
    }

    @PostMapping("/api/v1/admin/evaluation-periods/{id}/close")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<EvaluationPeriodResponse> closePeriod(@PathVariable Long id) {
        Long adminUserId = SecurityUtils.getCurrentUserId();
        return ApiResponse.success(evaluationPeriodService.closePeriod(adminUserId, id));
    }

    // Public / Authenticated student endpoint to get the currently active evaluation period
    @GetMapping("/api/v1/evaluation-periods/active")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<EvaluationPeriodResponse> getActivePeriod() {
        return ApiResponse.success(evaluationPeriodService.getActivePeriod());
    }
}
