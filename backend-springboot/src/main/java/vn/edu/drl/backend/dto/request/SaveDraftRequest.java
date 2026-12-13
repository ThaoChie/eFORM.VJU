package vn.edu.drl.backend.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
public class SaveDraftRequest {
    @NotNull(message = "Semester ID is required")
    private Long semesterId;
    private List<DraftDetail> details;

    @Data
    public static class DraftDetail {
        private Long criteriaId;
        private String criteriaCode;
        private BigDecimal studentScore;
        private String proofUrl;
    }
}
