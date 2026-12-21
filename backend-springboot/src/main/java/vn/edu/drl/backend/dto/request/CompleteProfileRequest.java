package vn.edu.drl.backend.dto.request;

import lombok.Data;

import java.time.LocalDate;

@Data
public class CompleteProfileRequest {
    private String userCode;
    private String fullName;
    private LocalDate dob;
    private Long departmentId;
    private Long majorId;
    private Long classId;
    private String academicCohort;
    private String signatureImage;
}
