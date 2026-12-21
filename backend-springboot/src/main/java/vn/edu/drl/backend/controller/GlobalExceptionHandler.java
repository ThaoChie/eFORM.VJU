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
import java.util.NoSuchElementException;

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
        String lower = detail.toLowerCase();
        if (lower.contains("value too long") || lower.contains("data truncation") || lower.contains("character varying")) {
            return new ResponseEntity<>(ApiResponse.error("VALIDATION_ERROR", "Độ dài dữ liệu vượt quá giới hạn cho phép."), HttpStatus.BAD_REQUEST);
        }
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

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFoundException(NoSuchElementException ex) {
        String msg = (ex.getMessage() != null && !ex.getMessage().isBlank())
                ? ex.getMessage()
                : "ERR-007: Không tìm thấy tài nguyên yêu cầu.";
        return new ResponseEntity<>(ApiResponse.error("NOT_FOUND", msg), HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler({RuntimeException.class, vn.edu.drl.backend.exception.BusinessException.class})
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(RuntimeException ex) {
        String msg = ex.getMessage();
        if (msg != null) {
            String trimmed = msg.trim();
            if (trimmed.equalsIgnoreCase("UNAUTHORIZED")) {
                return new ResponseEntity<>(ApiResponse.error("UNAUTHORIZED", "ERR-002: Email hoặc mật khẩu không chính xác."), HttpStatus.UNAUTHORIZED);
            }
            if (trimmed.startsWith("ACCOUNT_DISABLED")) {
                return new ResponseEntity<>(ApiResponse.error("ACCOUNT_DISABLED", trimmed.replaceFirst("^ACCOUNT_DISABLED:\\s*", "")), HttpStatus.FORBIDDEN);
            }
            if (trimmed.matches("(?i)^(403\\b|FORBIDDEN\\b).*")) {
                return new ResponseEntity<>(ApiResponse.error("FORBIDDEN", trimmed.replaceFirst("(?i)^(403\\s*Forbidden:\\s*|403:\\s*|FORBIDDEN:\\s*)", "")), HttpStatus.FORBIDDEN);
            }
            if (trimmed.matches("(?i)^(409\\b|CONFLICT\\b|FORM_LOCKED\\b).*")) {
                return new ResponseEntity<>(ApiResponse.error("CONFLICT", trimmed.replaceFirst("(?i)^(409\\s*CONFLICT:\\s*|409:\\s*|CONFLICT:\\s*)", "")), HttpStatus.CONFLICT);
            }
            if (trimmed.matches("(?i)^(422\\b|INVALID_TRANSITION\\b).*")) {
                return new ResponseEntity<>(ApiResponse.error("INVALID_TRANSITION", trimmed.replaceFirst("(?i)^(422:\\s*|INVALID_TRANSITION:\\s*)", "")), HttpStatus.UNPROCESSABLE_ENTITY);
            }
            if (trimmed.matches("(?i)^(404\\b|NOT_FOUND\\b|ERR-007\\b|ERR-048\\b).*")) {
                return new ResponseEntity<>(ApiResponse.error("NOT_FOUND", trimmed.replaceFirst("(?i)^(404:\\s*|NOT_FOUND:\\s*)", "")), HttpStatus.NOT_FOUND);
            }
        }
        return new ResponseEntity<>(ApiResponse.error("BAD_REQUEST", ex.getMessage()), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSizeExceeded(org.springframework.web.multipart.MaxUploadSizeExceededException ex) {
        return new ResponseEntity<>(ApiResponse.error("FILE_TOO_LARGE", "Dung lượng tệp vượt quá giới hạn tối đa cho phép (30MB). Vui lòng chọn tệp nhỏ hơn."), HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoResourceFound(org.springframework.web.servlet.resource.NoResourceFoundException ex) {
        return new ResponseEntity<>(ApiResponse.error("NOT_FOUND", "ERR-007: Không tìm thấy đường dẫn API yêu cầu."), HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(org.springframework.web.servlet.NoHandlerFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNoHandlerFound(org.springframework.web.servlet.NoHandlerFoundException ex) {
        return new ResponseEntity<>(ApiResponse.error("NOT_FOUND", "ERR-007: Không tìm thấy đường dẫn API yêu cầu."), HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(org.springframework.web.HttpRequestMethodNotSupportedException ex) {
        return new ResponseEntity<>(ApiResponse.error("METHOD_NOT_ALLOWED", "Phương thức HTTP không được hỗ trợ cho đường dẫn này."), HttpStatus.METHOD_NOT_ALLOWED);
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParam(org.springframework.web.bind.MissingServletRequestParameterException ex) {
        return new ResponseEntity<>(ApiResponse.error("VALIDATION_ERROR", "Thiếu tham số bắt buộc: " + ex.getParameterName()), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGenericException(Exception ex) {
        return new ResponseEntity<>(ApiResponse.error("INTERNAL_ERROR", "ERR-004: Đã xảy ra lỗi hệ thống. Vui lòng thử lại sau."), HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
