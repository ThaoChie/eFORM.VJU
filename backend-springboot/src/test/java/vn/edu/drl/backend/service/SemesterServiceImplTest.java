package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.drl.backend.dao.SemesterRepository;
import vn.edu.drl.backend.dto.request.SemesterRequest;
import vn.edu.drl.backend.dto.response.SemesterResponse;
import vn.edu.drl.backend.model.Semester;
import vn.edu.drl.backend.service.impl.SemesterServiceImpl;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SemesterServiceImplTest {

    @Mock
    private SemesterRepository semesterRepository;

    @InjectMocks
    private SemesterServiceImpl service;

    private Semester buildSemester(Long id, String code, boolean active) {
        Semester s = new Semester();
        s.setId(id);
        s.setSemesterCode(code);
        s.setSemesterName("Hoc ky 1");
        s.setAcademicYear("2026-2027");
        s.setIsActive(active);
        s.setStartDate(LocalDate.of(2026, 9, 1));
        s.setEndDate(LocalDate.of(2027, 1, 15));
        return s;
    }

    @Test
    void getAllAndById() {
        Semester s = buildSemester(1L, "HK1_2026", true);
        when(semesterRepository.findAll()).thenReturn(List.of(s));
        assertEquals(1, service.getAllSemesters().size());

        when(semesterRepository.findById(1L)).thenReturn(Optional.of(s));
        assertEquals("HK1_2026", service.getSemesterById(1L).getSemesterCode());

        when(semesterRepository.findById(2L)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class, () -> service.getSemesterById(2L));
    }

    @Test
    void createSemester_DeactivatesPreviousActiveAndHandlesDuplicate() {
        SemesterRequest req = new SemesterRequest();
        req.setSemesterCode("HK2_2026");
        req.setSemesterName("Hoc ky 2");
        req.setAcademicYear("2026-2027");
        req.setStartDate(LocalDate.of(2027, 2, 1));
        req.setEndDate(LocalDate.of(2027, 6, 15));
        req.setIsActive(true);

        Semester activeOld = buildSemester(1L, "HK1_2026", true);
        when(semesterRepository.existsBySemesterCode("HK2_2026")).thenReturn(false);
        when(semesterRepository.findByIsActiveTrue()).thenReturn(Optional.of(activeOld));
        when(semesterRepository.save(any(Semester.class))).thenAnswer(inv -> inv.getArgument(0));

        SemesterResponse res = service.createSemester(req);
        assertEquals("HK2_2026", res.getSemesterCode());
        assertFalse(activeOld.getIsActive());

        when(semesterRepository.existsBySemesterCode("HK2_2026")).thenReturn(true);
        assertThrows(RuntimeException.class, () -> service.createSemester(req));
    }

    @Test
    void updateAndDeleteSemester() {
        Semester existing = buildSemester(1L, "HK1_2026", false);
        when(semesterRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(semesterRepository.existsBySemesterCode("HK1_NEW")).thenReturn(false);
        when(semesterRepository.findByIsActiveTrue()).thenReturn(Optional.empty());
        when(semesterRepository.save(any(Semester.class))).thenAnswer(inv -> inv.getArgument(0));

        SemesterRequest req = new SemesterRequest();
        req.setSemesterCode("HK1_NEW");
        req.setSemesterName("New Name");
        req.setAcademicYear("2026-2027");
        req.setStartDate(LocalDate.of(2026, 9, 1));
        req.setEndDate(LocalDate.of(2027, 1, 15));
        req.setIsActive(true);

        SemesterResponse updated = service.updateSemester(1L, req);
        assertEquals("HK1_NEW", updated.getSemesterCode());

        when(semesterRepository.existsBySemesterCode("DUP")).thenReturn(true);
        req.setSemesterCode("DUP");
        assertThrows(RuntimeException.class, () -> service.updateSemester(1L, req));

        service.deleteSemester(1L);
        verify(semesterRepository).deleteById(1L);
    }

    @Test
    void businessRules_BR_SEM_01_to_04() {
        SemesterRequest badCode = new SemesterRequest();
        badCode.setSemesterCode("  ");
        assertThrows(RuntimeException.class, () -> service.createSemester(badCode));

        badCode.setSemesterCode("HK1 2026");
        assertThrows(RuntimeException.class, () -> service.createSemester(badCode));

        badCode.setSemesterCode("HK1_2026");
        badCode.setStartDate(LocalDate.of(2026, 10, 1));
        badCode.setEndDate(LocalDate.of(2026, 9, 1));
        assertThrows(RuntimeException.class, () -> service.createSemester(badCode));

        var periodRepo = mock(vn.edu.drl.backend.dao.EvaluationPeriodRepository.class);
        var formRepo = mock(vn.edu.drl.backend.dao.FormVersionRepository.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "evaluationPeriodRepository", periodRepo);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "formVersionRepository", formRepo);

        Semester existing = buildSemester(1L, "HK1_2026", true);
        vn.edu.drl.backend.model.EvaluationPeriod p = new vn.edu.drl.backend.model.EvaluationPeriod();
        p.setSemester(existing);
        p.setStatus(vn.edu.drl.backend.enu.EvaluationPeriodStatus.DANG_MO);
        when(periodRepo.findAll()).thenReturn(List.of(p));
        when(semesterRepository.findById(1L)).thenReturn(Optional.of(existing));

        SemesterRequest changeCode = new SemesterRequest();
        changeCode.setSemesterCode("HK1_CHANGED");
        assertThrows(RuntimeException.class, () -> service.updateSemester(1L, changeCode));

        SemesterRequest deactivate = new SemesterRequest();
        deactivate.setSemesterCode("HK1_2026");
        deactivate.setIsActive(false);
        assertThrows(RuntimeException.class, () -> service.updateSemester(1L, deactivate));
        assertThrows(RuntimeException.class, () -> service.deleteSemester(1L));
    }
}
