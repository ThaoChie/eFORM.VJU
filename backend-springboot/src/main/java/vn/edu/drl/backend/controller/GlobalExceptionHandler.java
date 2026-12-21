package vn.edu.drl.backend.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.security.access.AccessDeniedException;
import vn.edu.drl.backend.Wrapper.ApiResponse;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(error -> 
            errors.put(error.getField(), error.getDefaultMessage()));
        
        ApiResponse<Map<String, String>> response = ApiResponse.error("VALIDATION_ERROR", "Dữ liệu không hợp lệ");
        response.setData(errors);
        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDeniedException(AccessDeniedException ex) {
        String msg = (ex.getMessage() != null && !ex.getMessage().isBlank() && !"Access Denied".equalsIgnoreCase(ex.getMessage()))
                ? ex.getMessage()
                : "Không đủ quyền truy cập. Yêu cầu vai trò phù hợp để thực hiện thao tác này.";
        return new ResponseEntity<>(ApiResponse.error("FORBIDDEN", msg), HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(org.springframework.orm.ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiResponse<Void>> handleOptimisticLockingFailure(org.springframework.orm.ObjectOptimisticLockingFailureException ex) {
        return new ResponseEntity<>(ApiResponse.error("CONCURRENT_UPDATE", "ERR-008: Dữ liệu đã được cập nhật bởi người dùng khác. Vui lòng tải lại."), HttpStatus.CONFLICT);
    }

    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrityViolation(org.springframework.dao.DataIntegrityViolationException ex) {
        String msg = "Dữ liệu bị trùng lặp hoặc vi phạm ràng buộc cơ sở dữ liệu";
        String detail = ex.getMessage() != null ? ex.getMessage() : "";
        if (detail.contains("users_user_code_key") || detail.contains("user_code")) {
            msg = "Mã người dùng đã tồn tại trong hệ thống. Vui lòng chọn mã khác.";
        } else if (detail.contains("users_email_key") || detail.contains("email")) {
            msg = "Email đã tồn tại trong hệ thống. Vui lòng chọn email khác.";
        } else if (detail.contains("classes_class_code_key") || detail.contains("class_code")) {
            msg = "Mã lớp đã tồn tại trong hệ thống.";
        } else if (detail.contains("departments_dept_code_key") || detail.contains("dept_code")) {
            msg = "Mã khoa đã tồn tại trong hệ thống.";
        } else if (detail.contains("offices_office_code_key") || detail.contains("office_code")) {
            msg = "Mã phòng ban đã tồn tại trong hệ thống.";
        }
        return new ResponseEntity<>(ApiResponse.error("DUPLICATE_DATA", msg), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleHttpMessageNotReadable(org.springframework.http.converter.HttpMessageNotReadableException ex) {
        return new ResponseEntity<>(ApiResponse.error("INVALID_JSON", "Dữ liệu gửi lên không đúng định dạng JSON hợp lệ."), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodArgumentTypeMismatch(org.springframework.web.method.annotation.MethodArgumentTypeMismatchException ex) {
        return new ResponseEntity<>(ApiResponse.error("INVALID_PARAMETER", "Tham số truyền vào không đúng định dạng."), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler({
            org.springframework.web.multipart.support.MissingServletRequestPartException.class,
            org.springframework.web.bind.MissingServletRequestParameterException.class,
            org.springframework.web.multipart.MultipartException.class
    })
    public ResponseEntity<ApiResponse<Void>> handleMissingPartOrMultipart(Exception ex) {
        return new ResponseEntity<>(ApiResponse.error("ERR-045", "ERR-045: Vui lòng đính kèm tệp hợp lệ và đầy đủ tham số yêu cầu."), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(org.springframework.web.HttpRequestMethodNotSupportedException ex) {
        return new ResponseEntity<>(ApiResponse.error("METHOD_NOT_ALLOWED", "Phương thức HTTP không được hỗ trợ."), HttpStatus.METHOD_NOT_ALLOWED);
    }

    @ExceptionHandler(java.util.NoSuchElementException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(java.util.NoSuchElementException ex) {
        String msg = sanitizeMessage(ex.getMessage(), "Không tìm thấy dữ liệu yêu cầu.");
        return new ResponseEntity<>(ApiResponse.error("NOT_FOUND", msg), HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler({RuntimeException.class, vn.edu.drl.backend.exception.BusinessException.class})
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(RuntimeException ex) {
        String msg = ex.getMessage();
        if (msg != null && msg.equalsIgnoreCase("UNAUTHORIZED")) {
            return new ResponseEntity<>(ApiResponse.error("ERR-005", "ERR-005: Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại."), HttpStatus.UNAUTHORIZED);
        }
        if (msg != null && (msg.contains("403") || msg.contains("FORBIDDEN") || msg.contains("Forbidden"))) {
            return new ResponseEntity<>(ApiResponse.error("FORBIDDEN", sanitizeMessage(msg.replace("403 Forbidden: ", "").replace("403: ", ""), "Không đủ quyền truy cập.")), HttpStatus.FORBIDDEN);
        }
        if (msg != null && msg.contains("409")) {
            return new ResponseEntity<>(ApiResponse.error("CONFLICT", sanitizeMessage(msg.replace("409 CONFLICT: ", ""), "Dữ liệu xung đột.")), HttpStatus.CONFLICT);
        }
        if (msg != null && msg.contains("422")) {
            return new ResponseEntity<>(ApiResponse.error("INVALID_TRANSITION", sanitizeMessage(msg.replace("422: ", ""), "Chuyển đổi trạng thái không hợp lệ.")), HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return new ResponseEntity<>(ApiResponse.error("BAD_REQUEST", sanitizeMessage(msg, "Yêu cầu không hợp lệ.")), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSizeExceeded(org.springframework.web.multipart.MaxUploadSizeExceededException ex) {
        return new ResponseEntity<>(ApiResponse.error("FILE_TOO_LARGE", "Dung lượng tệp vượt quá giới hạn tối đa cho phép (30MB). Vui lòng chọn tệp nhỏ hơn."), HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGenericException(Exception ex) {
        String message = ex.getMessage();
        if (message != null && message.contains("409")) {
            return new ResponseEntity<>(ApiResponse.error("FORM_LOCKED", sanitizeMessage(message, "Phiếu đã bị khóa.")), HttpStatus.CONFLICT);
        }
        if (message != null && message.contains("422")) {
            return new ResponseEntity<>(ApiResponse.error("INVALID_TRANSITION", sanitizeMessage(message, "Thao tác không hợp lệ.")), HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return new ResponseEntity<>(ApiResponse.error("INTERNAL_ERROR", "Lỗi máy chủ nội bộ. Vui lòng thử lại sau."), HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private String sanitizeMessage(String raw, String fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String lower = raw.toLowerCase();
        if (lower.contains("java.") || lower.contains("javax.") || lower.contains("jakarta.")
                || lower.contains("org.springframework") || lower.contains("com.fasterxml.jackson")
                || lower.contains("json parse error") || lower.contains("unexpected character")
                || lower.contains("hibernate") || lower.contains("jdbc") || lower.contains("sql")) {
            return fallback;
        }
        return raw;
    }
}
