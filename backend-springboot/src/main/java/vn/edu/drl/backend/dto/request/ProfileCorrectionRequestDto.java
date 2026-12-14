package vn.edu.drl.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ProfileCorrectionRequestDto {
    @NotBlank(message = "Vui lòng chọn trường thông tin cần điều chỉnh")
    private String fieldName;

    private String fieldLabel;

    private String currentValue;

    @NotBlank(message = "Vui lòng nhập nội dung đề nghị điều chỉnh")
    private String requestedValue;

    @NotBlank(message = "Vui lòng nhập lý do điều chỉnh")
    private String reason;

    private String proofUrl;

    private String proofFileName;
}
