package vn.edu.drl.backend.service.impl;

import vn.edu.drl.backend.service.interfaces.*;

import vn.edu.drl.backend.service.interfaces.SemesterService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.drl.backend.dao.SemesterRepository;
import vn.edu.drl.backend.dto.request.SemesterRequest;
import vn.edu.drl.backend.dto.response.SemesterResponse;
import vn.edu.drl.backend.model.Semester;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SemesterServiceImpl implements SemesterService {
    private final SemesterRepository semesterRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private vn.edu.drl.backend.dao.EvaluationPeriodRepository evaluationPeriodRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private vn.edu.drl.backend.dao.FormVersionRepository formVersionRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private vn.edu.drl.backend.dao.ScoreFormRepository scoreFormRepository;

    public List<SemesterResponse> getAllSemesters() {
        return semesterRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public SemesterResponse getSemesterById(Long id) {
        Semester semester = semesterRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Semester not found"));
        return mapToResponse(semester);
    }

    @Transactional
    public SemesterResponse createSemester(SemesterRequest request) {
        String code = normalizeAndValidateCode(request.getSemesterCode());
        request.setSemesterCode(code);
        validateDates(request.getStartDate(), request.getEndDate(), null);
        if (semesterRepository.existsBySemesterCode(code)) {
            throw new RuntimeException("ERR-031: Mã học kỳ đã tồn tại");
        }

        if (Boolean.TRUE.equals(request.getIsActive())) {
            deactivateCurrentActiveSemester();
        }

        Semester semester = new Semester();
        mapToEntity(request, semester);
        
        Semester saved = semesterRepository.save(semester);
        return mapToResponse(saved);
    }

    @Transactional
    public SemesterResponse updateSemester(Long id, SemesterRequest request) {
        Semester semester = semesterRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Semester not found"));

        String code = normalizeAndValidateCode(request.getSemesterCode());
        request.setSemesterCode(code);
        validateDates(request.getStartDate(), request.getEndDate(), id);

        boolean codeChanged = !semester.getSemesterCode().equals(code);
        if (codeChanged && isLinkedToPeriodOrForm(id)) {
            throw new vn.edu.drl.backend.exception.BusinessException("BR-SEM-03: Không được thay đổi mã học kỳ đã gắn với đợt chấm ĐRL hoặc phiên bản biểu mẫu.");
        }

        if (codeChanged && semesterRepository.existsBySemesterCode(code)) {
            throw new RuntimeException("ERR-031: Mã học kỳ đã tồn tại");
        }

        if (Boolean.FALSE.equals(request.getIsActive()) && Boolean.TRUE.equals(semester.getIsActive()) && hasActiveEvaluationPeriod(id)) {
            throw new vn.edu.drl.backend.exception.BusinessException("BR-SEM-04: Không thể vô hiệu hóa học kỳ đang có đợt chấm ĐRL ở trạng thái Đang mở.");
        }

        if (Boolean.TRUE.equals(request.getIsActive()) && !Boolean.TRUE.equals(semester.getIsActive())) {
            deactivateCurrentActiveSemester();
        }

        mapToEntity(request, semester);
        
        Semester updated = semesterRepository.save(semester);
        return mapToResponse(updated);
    }

    @Transactional
    public void deleteSemester(Long id) {
        if (hasActiveEvaluationPeriod(id)) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-035 / BR-SEM-04: Không thể xóa học kỳ đang có đợt chấm ĐRL ở trạng thái Đang mở.");
        }
        if (isLinkedToPeriodOrForm(id) || hasScoreForms(id)) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-035 / BR-SEM-04: Không thể xóa học kỳ đã phát sinh kỳ chấm ĐRL, phiên bản biểu mẫu hoặc phiếu đánh giá.");
        }
        semesterRepository.deleteById(id);
    }

    private String normalizeAndValidateCode(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new vn.edu.drl.backend.exception.BusinessException("BR-SEM-01: Mã học kỳ không được để trống.");
        }
        String trimmed = raw.trim();
        if (trimmed.chars().anyMatch(Character::isWhitespace)) {
            throw new vn.edu.drl.backend.exception.BusinessException("BR-SEM-01: Mã học kỳ không được chứa khoảng trắng.");
        }
        return trimmed.toUpperCase();
    }

    private void validateDates(java.time.LocalDate start, java.time.LocalDate end, Long excludeId) {
        if (start == null || end == null) {
            throw new vn.edu.drl.backend.exception.BusinessException("BR-SEM-02: Ngày bắt đầu và ngày kết thúc học kỳ là bắt buộc.");
        }
        if (!start.isBefore(end)) {
            throw new vn.edu.drl.backend.exception.BusinessException("BR-SEM-02: Ngày bắt đầu học kỳ phải nhỏ hơn ngày kết thúc.");
        }
        List<Semester> all = semesterRepository.findAll();
        if (all != null) {
            for (Semester other : all) {
                if (excludeId != null && excludeId.equals(other.getId())) continue;
                if (other.getStartDate() != null && other.getEndDate() != null) {
                    if (!end.isBefore(other.getStartDate()) && !start.isAfter(other.getEndDate())) {
                        throw new vn.edu.drl.backend.exception.BusinessException(
                                "BR-SEM-02: Thời gian học kỳ bị chồng lấn với học kỳ \"" + other.getSemesterName() + "\" (" + other.getSemesterCode() + ")."
                        );
                    }
                }
            }
        }
    }

    private boolean isLinkedToPeriodOrForm(Long semesterId) {
        boolean linkedPeriod = evaluationPeriodRepository != null && evaluationPeriodRepository.findAll().stream()
                .anyMatch(p -> p.getSemester() != null && semesterId.equals(p.getSemester().getId()));
        boolean linkedForm = formVersionRepository != null && formVersionRepository.findAll().stream()
                .anyMatch(f -> f.getSemester() != null && semesterId.equals(f.getSemester().getId()));
        return linkedPeriod || linkedForm;
    }

    private boolean hasScoreForms(Long semesterId) {
        if (scoreFormRepository == null) return false;
        List<?> forms = scoreFormRepository.findBySemesterId(semesterId);
        return forms != null && !forms.isEmpty();
    }

    private boolean hasActiveEvaluationPeriod(Long semesterId) {
        if (evaluationPeriodRepository == null) return false;
        return evaluationPeriodRepository.findAll().stream()
                .anyMatch(p -> p.getSemester() != null && semesterId.equals(p.getSemester().getId())
                        && p.getStatus() == vn.edu.drl.backend.enu.EvaluationPeriodStatus.DANG_MO);
    }

    private void deactivateCurrentActiveSemester() {
        semesterRepository.findByIsActiveTrue().ifPresent(activeSemester -> {
            activeSemester.setIsActive(false);
            semesterRepository.save(activeSemester);
        });
    }

    private void mapToEntity(SemesterRequest request, Semester semester) {
        semester.setSemesterCode(request.getSemesterCode());
        semester.setSemesterName(request.getSemesterName());
        semester.setAcademicYear(request.getAcademicYear());
        semester.setIsActive(request.getIsActive());
        semester.setStartDate(request.getStartDate());
        semester.setEndDate(request.getEndDate());
    }

    private SemesterResponse mapToResponse(Semester semester) {
        SemesterResponse response = new SemesterResponse();
        response.setId(semester.getId());
        response.setSemesterCode(semester.getSemesterCode());
        response.setSemesterName(semester.getSemesterName());
        response.setAcademicYear(semester.getAcademicYear());
        response.setIsActive(semester.getIsActive());
        response.setStartDate(semester.getStartDate());
        response.setEndDate(semester.getEndDate());
        return response;
    }
}
