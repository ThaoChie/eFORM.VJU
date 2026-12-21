package vn.edu.drl.backend.service.impl;

import vn.edu.drl.backend.service.interfaces.*;

import vn.edu.drl.backend.service.interfaces.ReportService;

import lombok.RequiredArgsConstructor;
import java.math.BigDecimal;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.response.WorkflowQueueItemResponse;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.model.ScoreForm;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.security.SecurityUtils;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import vn.edu.drl.backend.model.ScoreFormDetail;
import org.springframework.core.io.InputStreamResource;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private final EntityManager entityManager;
    private final UserRepository userRepository;
    private final ScoreFormRepository scoreFormRepository;
    private final vn.edu.drl.backend.dao.ScoreFormDetailRepository scoreFormDetailRepository;
    private final StorageService storageService;

    public Page<WorkflowQueueItemResponse> getAggregate(String studentCode, Long classId, Long deptId, String academicCohort, Long semesterId, int page, int size) {
        Long userId = SecurityUtils.getCurrentUserId();
        User currentUser = userRepository.findById(userId).orElseThrow();

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<ScoreForm> cq = cb.createQuery(ScoreForm.class);
        Root<ScoreForm> root = cq.from(ScoreForm.class);
        
        // Eager fetch student and nested class/department to eliminate N+1 queries
        Fetch<ScoreForm, User> studentFetch = root.fetch("student", JoinType.LEFT);
        studentFetch.fetch("classEntity", JoinType.LEFT);
        studentFetch.fetch("department", JoinType.LEFT);

        List<Predicate> predicates = buildPredicates(cb, root, currentUser, studentCode, classId, deptId, academicCohort, semesterId);
        if (!predicates.isEmpty()) {
            cq.where(predicates.toArray(new Predicate[0]));
        }

        // Count query
        CriteriaQuery<Long> countCq = cb.createQuery(Long.class);
        Root<ScoreForm> countRoot = countCq.from(ScoreForm.class);
        List<Predicate> countPredicates = buildPredicates(cb, countRoot, currentUser, studentCode, classId, deptId, academicCohort, semesterId);
        countCq.select(cb.count(countRoot));
        if (!countPredicates.isEmpty()) {
            countCq.where(countPredicates.toArray(new Predicate[0]));
        }
        Long total = entityManager.createQuery(countCq).getSingleResult();

        TypedQuery<ScoreForm> query = entityManager.createQuery(cq);
        query.setFirstResult(page * size);
        query.setMaxResults(size);

        List<ScoreForm> results = query.getResultList();

        List<WorkflowQueueItemResponse> dtos = results.stream().map(f -> {
            WorkflowQueueItemResponse dto = new WorkflowQueueItemResponse();
            dto.setId(f.getId());
            dto.setStudentId(f.getStudent() != null ? f.getStudent().getId() : null);
            dto.setStudentCode(f.getStudent() != null ? f.getStudent().getUserCode() : "");
            dto.setStudentName(f.getStudent() != null ? f.getStudent().getFullName() : "");
            dto.setClassName(f.getStudent() != null && f.getStudent().getClassEntity() != null ? f.getStudent().getClassEntity().getClassName() : "");
            dto.setDepartmentName(f.getStudent() != null && f.getStudent().getDepartment() != null ? f.getStudent().getDepartment().getDeptName() : "");
            dto.setAcademicCohort(f.getStudent() != null ? f.getStudent().getAcademicCohort() : "");
            dto.setStatus(f.getStatus());
            dto.setStudentTotal(f.getStudentTotal());
            dto.setClassTotal(f.getClassTotal());

            BigDecimal finalScore = f.getFinalTotal() != null ? f.getFinalTotal() : (f.getClassTotal() != null ? f.getClassTotal() : f.getStudentTotal());
            dto.setFinalTotal(finalScore);

            String rank = f.getRanking();
            if (rank == null && finalScore != null) {
                double val = finalScore.doubleValue();
                if (val >= 90) rank = "Xuất sắc";
                else if (val >= 80) rank = "Tốt";
                else if (val >= 65) rank = "Khá";
                else if (val >= 50) rank = "Trung bình";
                else if (val >= 35) rank = "Yếu";
                else rank = "Kém";
            }
            dto.setRanking(rank);
            dto.setPdfFileUrl(f.getPdfFileUrl());
            dto.setSubmittedAt(f.getUpdatedAt() != null ? f.getUpdatedAt() : f.getCreatedAt());
            return dto;
        }).collect(Collectors.toList());

        return new PageImpl<>(dtos, PageRequest.of(page, size), total);
    }

    public ByteArrayInputStream exportExcel(String studentCode, Long classId, Long deptId, String academicCohort, Long semesterId) {
        Long userId = SecurityUtils.getCurrentUserId();
        User currentUser = userRepository.findById(userId).orElseThrow();

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<ScoreForm> cq = cb.createQuery(ScoreForm.class);
        Root<ScoreForm> root = cq.from(ScoreForm.class);
        
        // Eager fetch student and nested class/department to eliminate N+1 queries
        Fetch<ScoreForm, User> studentFetch = root.fetch("student", JoinType.LEFT);
        studentFetch.fetch("classEntity", JoinType.LEFT);
        studentFetch.fetch("department", JoinType.LEFT);

        List<Predicate> predicates = buildPredicates(cb, root, currentUser, studentCode, classId, deptId, academicCohort, semesterId);
        if (!predicates.isEmpty()) {
            cq.where(predicates.toArray(new Predicate[0]));
        }

        List<ScoreForm> forms = entityManager.createQuery(cq).getResultList();

        try (Workbook workbook = new SXSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Report");

            // Header
            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("STT");
            headerRow.createCell(1).setCellValue("Họ và tên");
            headerRow.createCell(2).setCellValue("Mã sinh viên");
            headerRow.createCell(3).setCellValue("Khóa");
            headerRow.createCell(4).setCellValue("Khoa");
            headerRow.createCell(5).setCellValue("Lớp");
            headerRow.createCell(6).setCellValue("Tổng điểm ĐRL");
            headerRow.createCell(7).setCellValue("Xếp loại");

            int rowIdx = 1;
            for (ScoreForm form : forms) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue((double) rowIdx - 1);
                row.createCell(1).setCellValue(form.getStudent().getFullName());
                row.createCell(2).setCellValue(form.getStudent().getUserCode());
                row.createCell(3).setCellValue(form.getStudent().getAcademicCohort() != null ? form.getStudent().getAcademicCohort() : "");
                row.createCell(4).setCellValue(form.getStudent().getDepartment() != null ? form.getStudent().getDepartment().getDeptName() : "");
                row.createCell(5).setCellValue(form.getStudent().getClassEntity() != null ? form.getStudent().getClassEntity().getClassName() : "");
                BigDecimal finalScore = form.getFinalTotal() != null ? form.getFinalTotal() : (form.getClassTotal() != null ? form.getClassTotal() : form.getStudentTotal());
                row.createCell(6).setCellValue(finalScore != null ? finalScore.doubleValue() : 0.0);

                String rank = form.getRanking();
                if (rank == null && finalScore != null) {
                    double val = finalScore.doubleValue();
                    if (val >= 90) rank = "Xuất sắc";
                    else if (val >= 80) rank = "Tốt";
                    else if (val >= 65) rank = "Khá";
                    else if (val >= 50) rank = "Trung bình";
                    else if (val >= 35) rank = "Yếu";
                    else rank = "Kém";
                }
                row.createCell(7).setCellValue(rank != null ? rank : "");
            }

            workbook.write(out);
            return new ByteArrayInputStream(out.toByteArray());
        } catch (Exception e) {
            throw new RuntimeException("Failed to export excel data: " + e.getMessage());
        }
    }

    private List<Predicate> buildPredicates(CriteriaBuilder cb, Root<ScoreForm> root, User currentUser, String studentCode, Long classId, Long deptId, String academicCohort, Long semesterId) {
        List<Predicate> predicates = new ArrayList<>();
        
        // Scope restrictions
        if (currentUser.getRole() == Role.DEAN) {
            if (currentUser.getDepartment() == null) throw new RuntimeException("Dean has no department");
            predicates.add(cb.equal(root.get("student").get("department").get("id"), currentUser.getDepartment().getId()));
        } else if (currentUser.getRole() == Role.ADMIN) {
            if (deptId != null) {
                predicates.add(cb.equal(root.get("student").get("department").get("id"), deptId));
            }
        } else {
            throw new RuntimeException("403 Forbidden");
        }

        // Filters
        if (studentCode != null && !studentCode.trim().isEmpty()) {
            String kw = "%" + studentCode.trim().toLowerCase() + "%";
            predicates.add(cb.or(
                cb.like(cb.lower(root.get("student").get("userCode")), kw),
                cb.like(cb.lower(root.get("student").get("fullName")), kw)
            ));
        }
        if (classId != null) {
            predicates.add(cb.equal(root.get("student").get("classEntity").get("id"), classId));
        }
        if (academicCohort != null && !academicCohort.isEmpty()) {
            predicates.add(cb.equal(root.get("student").get("academicCohort"), academicCohort));
        }
        if (semesterId != null) {
            predicates.add(cb.equal(root.get("semester").get("id"), semesterId));
        }

        return predicates;
    }

    private void verifyFormAccessScope(ScoreForm form) {
        Long userId = SecurityUtils.getCurrentUserId();
        if (userId == null) {
            throw new org.springframework.security.access.AccessDeniedException("401 Unauthorized");
        }
        User currentUser = userRepository.findById(userId)
                .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("401 Unauthorized"));

        if (currentUser.getRole() == Role.ADMIN) {
            return;
        }
        User student = form.getStudent();
        if (currentUser.getRole() == Role.DEAN) {
            Long deanDeptId = currentUser.getDepartment() != null ? currentUser.getDepartment().getId() : null;
            Long studentDeptId = (student != null && student.getDepartment() != null) ? student.getDepartment().getId() : null;
            if (deanDeptId == null || !deanDeptId.equals(studentDeptId)) {
                throw new org.springframework.security.access.AccessDeniedException("ERR-006: Không có quyền truy cập dữ liệu của khoa khác.");
            }
            return;
        }
        if (currentUser.getRole() == Role.CLASS_LEADER) {
            Long leaderClassId = currentUser.getClassEntity() != null ? currentUser.getClassEntity().getId() : null;
            Long studentClassId = (student != null && student.getClassEntity() != null) ? student.getClassEntity().getId() : null;
            boolean isSelf = student != null && userId.equals(student.getId());
            if (!isSelf && (leaderClassId == null || !leaderClassId.equals(studentClassId))) {
                throw new org.springframework.security.access.AccessDeniedException("ERR-006: Không có quyền truy cập dữ liệu của lớp khác.");
            }
            return;
        }
        if (student == null || !userId.equals(student.getId())) {
            throw new org.springframework.security.access.AccessDeniedException("ERR-006: Không có quyền truy cập phiếu của sinh viên khác.");
        }
    }

    public InputStreamResource exportProofsZip(Long formId) {
        ScoreForm form = scoreFormRepository.findById(formId).orElseThrow(() -> new RuntimeException("Form not found"));
        verifyFormAccessScope(form);
        List<ScoreFormDetail> details = scoreFormDetailRepository.findByScoreFormId(formId);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (ScoreFormDetail detail : details) {
                if (detail.getProofUrl() != null && !detail.getProofUrl().isEmpty()) {
                    String url = detail.getProofUrl();
                    String fileName = url.substring(url.lastIndexOf('/') + 1);
                    
                    String extension = "";
                    int dotIndex = fileName.lastIndexOf('.');
                    if (dotIndex != -1) {
                        extension = fileName.substring(dotIndex);
                        fileName = fileName.substring(0, dotIndex);
                    } else {
                        extension = ".jpg"; // fallback extension
                    }
                    fileName = fileName + "_" + detail.getId() + extension;
                    
                    byte[] fileBytes;
                    try {
                        fileBytes = storageService.getFileBytes("proofs", url);
                    } catch (Exception e) {
                        fileBytes = new byte[0]; // fallback
                    }
                    if (fileBytes != null && fileBytes.length > 0) {
                        ZipEntry entry = new ZipEntry(fileName);
                        zos.putNextEntry(entry);
                        zos.write(fileBytes);
                        zos.closeEntry();
                    }
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to zip proofs: " + e.getMessage());
        }
        return new InputStreamResource(new ByteArrayInputStream(baos.toByteArray()));
    }

    public String getSignedPdfUrl(Long formId) {
        ScoreForm form = scoreFormRepository.findById(formId).orElseThrow(() -> new RuntimeException("Form not found"));
        verifyFormAccessScope(form);
        if (form.getStatus() != vn.edu.drl.backend.enu.ScoreFormStatus.DEAN_APPROVED) {
            throw new RuntimeException("ERR-046: Phiếu chưa hoàn tất ký.");
        }
        String key = form.getPdfFileUrl();
        if (key == null || key.isBlank()) {
            throw new RuntimeException("ERR-046: Chưa có tệp PDF chính thức.");
        }
        if (key.startsWith("http://") || key.startsWith("https://")) {
            return key;
        }
        try {
            return storageService.getPresignedUrl("signed-pdfs", key);
        } catch (Exception e) {
            return key;
        }
    }
}
