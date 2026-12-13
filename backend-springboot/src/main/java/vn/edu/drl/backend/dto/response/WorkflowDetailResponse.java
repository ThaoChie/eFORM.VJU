package vn.edu.drl.backend.dto.response;

import lombok.Data;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import java.math.BigDecimal;
import java.util.List;

@Data
public class WorkflowDetailResponse {
    private Long scoreFormId;
    private Long studentId;
    private Boolean isSelfReview;
    private String studentName;
    private String studentCode;
    private java.time.LocalDate dob;
    private String className;
    private String majorName;
    private String departmentName;
    private String academicCohort;
    private String semesterName;
    private Long semesterId;
    private String ranking;
    private String studentSignature;
    private String classSignature;
    private String deanSignature;
    private String classLeaderName;
    private String deanName;
    private ScoreFormStatus status;
    private BigDecimal studentTotal;
    private BigDecimal classTotal;
    private BigDecimal finalTotal;
    private Boolean hasDraftReview;
    private String classComment;
    private String templateLayoutJson;
    private List<WorkflowDetailItem> details;
    private List<EditorFormResponse.AuditLogItem> auditLogs;

    @Data
    public static class WorkflowDetailItem {
        private Long criteriaId;
        private String criteriaCode;
        private String title;
        private BigDecimal maxScore;
        private Boolean requiresProof;
        private BigDecimal studentScore;
        private BigDecimal classScore;
        private String proofUrl;
        private String studentNote;
        private String classNote;
    }
}
