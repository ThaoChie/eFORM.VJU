package vn.edu.drl.backend.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class ProfileCorrectionResponse {
    private Long id;
    private Long userId;
    private String userCode;
    private String userFullName;
    private String userEmail;
    private String fieldName;
    private String fieldLabel;
    private String currentValue;
    private String requestedValue;
    private String reason;
    private String proofUrl;
    private String proofFileName;
    private String status;
    private String adminNote;
    private String reviewedByName;
    private Instant reviewedAt;
    private Instant createdAt;
}
