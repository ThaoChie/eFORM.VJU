package vn.edu.drl.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import vn.edu.drl.backend.enu.FieldDataType;
import java.math.BigDecimal;

@Data
public class FieldMasterRequest {
    @NotBlank(message = "Mã trường không được để trống.")
    @Size(max = 100, message = "Mã trường không được vượt quá 100 ký tự.")
    @Pattern(regexp = "^[a-z][a-z0-9_]*$", message = "ERR-042: Mã trường phải tuân thủ định dạng snake_case (bắt đầu bằng chữ thường, gồm chữ thường, số, gạch dưới).")
    private String fieldCode;

    @NotBlank(message = "Tên trường không được để trống.")
    @Size(max = 255, message = "Tên trường không được vượt quá 255 ký tự.")
    private String fieldName;

    @NotNull(message = "Kiểu dữ liệu không được để trống.")
    private FieldDataType dataType;

    private String category;
    private Boolean isRequired;
    private BigDecimal minValue;
    private BigDecimal maxValue;
    private String regexPattern;
    private String description;
    private Boolean isActive;
}
