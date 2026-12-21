package vn.edu.drl.backend.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.List;

@Data
public class PublicVerifyResponse {
    private Long scoreFormId;
    private String status;
    private Instant approvedAt;
    private String hash;
    private String studentName;
    private String studentCodeMasked;
    private String className;
    private String facultyName;
    private String semesterName;
    private String academicYear;
    private String digitalSignatureType;
    private String certificateIssuer;
    private Boolean isPadesCertified;
    private List<SignerInfo> signers;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SignerInfo {
        private String role;
        private String signerName;
        private Instant signedAt;
        private Integer signOrder;
    }
}
