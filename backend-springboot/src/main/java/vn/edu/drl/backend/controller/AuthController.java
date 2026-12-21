package vn.edu.drl.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import vn.edu.drl.backend.Wrapper.ApiResponse;
import vn.edu.drl.backend.dto.request.ChangePasswordRequest;
import vn.edu.drl.backend.dto.request.LoginRequest;
import vn.edu.drl.backend.dto.response.AuthResponse;
import vn.edu.drl.backend.security.SecurityUtils;
import vn.edu.drl.backend.service.interfaces.AuthService;

import java.util.Map;
import java.util.NoSuchElementException;

@RestController
@RequestMapping({"/api/v1/auth", "/api/auth"})
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        try {
            return ResponseEntity.ok(ApiResponse.success(authService.login(request)));
        } catch (RuntimeException ex) {
            String msg = ex.getMessage();
            if (msg != null && (msg.startsWith("ACCOUNT_DISABLED") || msg.contains("vô hiệu hóa"))) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(ApiResponse.error("ERR-003", "ERR-003: Tài khoản của bạn đã bị vô hiệu hóa. Vui lòng liên hệ quản trị viên."));
            }
            if (msg != null && (msg.startsWith("FORBIDDEN") || msg.contains("bị khóa"))) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN)
                        .body(ApiResponse.error("ERR-003", "ERR-003: Tài khoản đã bị vô hiệu hóa hoặc bị khóa."));
            }
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("ERR-002", "ERR-002: Email hoặc mật khẩu không chính xác."));
        }
    }

    @GetMapping("/me")
    public ApiResponse<vn.edu.drl.backend.dto.response.AuthUserResponse> me() {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        return ApiResponse.success(authService.me(currentUserId));
    }

    @PutMapping("/change-password")
    public ResponseEntity<ApiResponse<Map<String, Object>>> changePassword(@RequestBody(required = false) ChangePasswordRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.error("UNAUTHORIZED", "Vui lòng đăng nhập để thực hiện thao tác này"));
        }

        try {
            authService.changePassword(currentUserId, request);
            ApiResponse<Map<String, Object>> response = ApiResponse.<Map<String, Object>>builder()
                    .success(true)
                    .code("OK")
                    .message("Đổi mật khẩu thành công")
                    .data(Map.of("success", true, "message", "Đổi mật khẩu thành công"))
                    .build();
            return ResponseEntity.ok(response);
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("NOT_FOUND", ex.getMessage()));
        } catch (SecurityException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(ApiResponse.error("FORBIDDEN", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ApiResponse.error("BAD_REQUEST", ex.getMessage()));
        }
    }

    @PostMapping("/forgot-password")
    public ApiResponse<Map<String, String>> forgotPassword(@Valid @RequestBody vn.edu.drl.backend.dto.request.ForgotPasswordRequest request) {
        authService.forgotPassword(request.getEmail());
        return ApiResponse.success(Map.of("message", "Nếu email tồn tại trong hệ thống, hướng dẫn đặt lại mật khẩu đã được gửi đến hộp thư của bạn."));
    }

    @PostMapping("/verify-reset-otp")
    public ApiResponse<Map<String, String>> verifyResetOtp(@RequestBody Map<String, String> body) {
        authService.verifyResetOtp(body != null ? body.get("email") : null, body != null ? body.get("otp") : null);
        return ApiResponse.success(Map.of("message", "Mã OTP hợp lệ. Vui lòng nhập mật khẩu mới."));
    }

    @PostMapping("/reset-password")
    public ApiResponse<Map<String, String>> resetPassword(@Valid @RequestBody vn.edu.drl.backend.dto.request.ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ApiResponse.success(Map.of("message", "Đặt lại mật khẩu thành công. Vui lòng đăng nhập bằng mật khẩu mới."));
    }

    @PutMapping("/notification-preferences")
    public ApiResponse<Map<String, String>> updateNotificationPreferences(@RequestBody vn.edu.drl.backend.dto.request.NotificationPreferencesRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        authService.updateNotificationPreferences(currentUserId, request);
        return ApiResponse.success(Map.of("message", "Cập nhật tùy chọn thông báo thành công."));
    }

    @PostMapping("/profile-error-ticket")
    public ApiResponse<Map<String, String>> reportProfileError(@RequestBody Map<String, String> body) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        authService.reportProfileError(
                currentUserId,
                body != null ? body.get("fieldName") : null,
                body != null ? body.get("description") : null,
                body != null ? body.get("evidenceUrl") : null
        );
        return ApiResponse.success(Map.of("message", "Đã gửi yêu cầu điều chỉnh thông tin tới Quản trị viên."));
    }

    @PutMapping("/complete-profile")
    public ApiResponse<vn.edu.drl.backend.dto.response.AuthUserResponse> completeProfile(@RequestBody Map<String, String> body) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        return ApiResponse.success(authService.completeProfile(
                currentUserId,
                body != null ? body.get("fullName") : null,
                body != null ? body.get("dob") : null
        ));
    }
}
