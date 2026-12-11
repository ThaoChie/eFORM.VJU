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

    @ExceptionHandler({RuntimeException.class, vn.edu.drl.backend.exception.BusinessException.class})
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(RuntimeException ex) {
        String msg = ex.getMessage();
        if (msg != null && (msg.contains("403") || msg.contains("FORBIDDEN") || msg.contains("Forbidden"))) {
            return new ResponseEntity<>(ApiResponse.error("FORBIDDEN", msg.replace("403 Forbidden: ", "").replace("403: ", "")), HttpStatus.FORBIDDEN);
        }
        if (msg != null && msg.contains("409")) {
            return new ResponseEntity<>(ApiResponse.error("CONFLICT", msg.replace("409 CONFLICT: ", "")), HttpStatus.CONFLICT);
        }
        if (msg != null && msg.contains("422")) {
            return new ResponseEntity<>(ApiResponse.error("INVALID_TRANSITION", msg.replace("422: ", "")), HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return new ResponseEntity<>(ApiResponse.error("BAD_REQUEST", ex.getMessage()), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSizeExceeded(org.springframework.web.multipart.MaxUploadSizeExceededException ex) {
        return new ResponseEntity<>(ApiResponse.error("FILE_TOO_LARGE", "Dung lượng tệp vượt quá giới hạn tối đa cho phép (30MB). Vui lòng chọn tệp nhỏ hơn."), HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGenericException(Exception ex) {
        String message = ex.getMessage();
        if (message != null && message.contains("409")) {
            return new ResponseEntity<>(ApiResponse.error("FORM_LOCKED", message), HttpStatus.CONFLICT);
        }
        if (message != null && message.contains("422")) {
            return new ResponseEntity<>(ApiResponse.error("INVALID_TRANSITION", message), HttpStatus.UNPROCESSABLE_ENTITY);
        }
        return new ResponseEntity<>(ApiResponse.error("INTERNAL_ERROR", "Lỗi máy chủ nội bộ" + (message != null && !message.isEmpty() ? ": " + message : "")), HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
