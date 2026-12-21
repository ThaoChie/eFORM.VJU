package vn.edu.drl.backend.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
@Data
public class DepartmentRequest {
    @NotBlank(message = "Mã khoa không được để trống")
    @Size(max = 50, message = "Mã khoa không được vượt quá 50 ký tự")
    private String deptCode;
    @NotBlank(message = "Tên khoa không được để trống")
    @Size(max = 150, message = "Tên khoa không được vượt quá 150 ký tự")
    private String deptName;
    private Integer status;
    private Long deanId;
}
