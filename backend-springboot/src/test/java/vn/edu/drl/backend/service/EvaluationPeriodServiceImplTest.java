package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.request.EvaluationPeriodRequest;
import vn.edu.drl.backend.dto.request.ExtendDeadlineRequest;
import vn.edu.drl.backend.dto.response.EvaluationPeriodFormOptionsResponse;
import vn.edu.drl.backend.dto.response.EvaluationPeriodResponse;
import vn.edu.drl.backend.enu.EvaluationPeriodStatus;
import vn.edu.drl.backend.enu.FormVersionStatus;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.impl.EvaluationPeriodServiceImpl;
import vn.edu.drl.backend.service.interfaces.EmailService;
import vn.edu.drl.backend.service.interfaces.NotificationService;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EvaluationPeriodServiceImplTest {

    @Mock private EvaluationPeriodRepository evaluationPeriodRepository;
    @Mock private SemesterRepository semesterRepository;
    @Mock private FormVersionRepository formVersionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuditLogRepository auditLogRepository;
    @Mock private ScoreFormRepository scoreFormRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private ClassRepository classRepository;
    @Mock private NotificationService notificationService;
    @Mock private EmailService emailService;

    @InjectMocks
    private EvaluationPeriodServiceImpl service;

    private User admin;
    private Semester semester;
    private FormVersion formVersion;
    private EvaluationPeriod period;

    @BeforeEach
    void setUp() {
        admin = new User();
        admin.setId(1L);
        admin.setFullName("Admin");

        semester = new Semester();
        semester.setId(10L);
        semester.setSemesterCode("HK1_2026");
        semester.setSemesterName("HK1");
        semester.setAcademicYear("2026-2027");
        semester.setIsActive(false);

        formVersion = new FormVersion();
        formVersion.setId(20L);
        formVersion.setFormCode("DRL");
        formVersion.setFormName("DRL 2026");
        formVersion.setVersionNo("v1.0");
        formVersion.setStatus(FormVersionStatus.ACTIVE);
        formVersion.setSemester(semester);

        period = EvaluationPeriod.builder()
                .id(100L)
                .periodCode("DRL_HK1_2026")
                .semester(semester)
                .formVersion(formVersion)
                .applicationScope("Toàn trường")
                .startDate(LocalDate.now())
                .studentDeadline(LocalDate.now().plusDays(10))
                .classDeadline(LocalDate.now().plusDays(17))
                .deanDeadline(LocalDate.now().plusDays(24))
                .submissionDeadline(LocalDate.now().plusDays(10))
                .status(EvaluationPeriodStatus.CHUA_MO)
                .isLocked(false)
                .createdBy(admin)
                .build();
    }

    @Test
    void search_GetById_GetFormOptions() {
        when(evaluationPeriodRepository.searchPeriods("%hk1%", 10L, EvaluationPeriodStatus.CHUA_MO))
                .thenReturn(List.of(period));
        assertEquals(1, service.searchPeriods("HK1", 10L, EvaluationPeriodStatus.CHUA_MO).size());

        AuditLog log = new AuditLog();
        log.setId(1L);
        log.setUser(admin);
        log.setAction("CREATE_PERIOD");
        log.setCreatedAt(Instant.now());
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));
        when(auditLogRepository.findByEvaluationPeriodIdOrderByCreatedAtDesc(100L)).thenReturn(List.of(log));

        EvaluationPeriodResponse resp = service.getPeriodById(100L);
        assertEquals("DRL_HK1_2026", resp.getPeriodCode());
        assertEquals(1, resp.getHistory().size());

        when(semesterRepository.findAll()).thenReturn(List.of(semester));
        when(formVersionRepository.findAll()).thenReturn(List.of(formVersion));
        when(departmentRepository.findAll()).thenReturn(List.of());
        when(classRepository.findAll()).thenReturn(List.of());
        EvaluationPeriodFormOptionsResponse opts = service.getFormOptions();
        assertEquals(1, opts.getSemesters().size());
        assertEquals(1, opts.getFormVersions().size());
    }

    @Test
    void create_Update_Deactivate_Period() {
        EvaluationPeriodRequest req = new EvaluationPeriodRequest();
        req.setPeriodCode("DRL_HK1_2026");
        req.setSemesterId(10L);
        req.setFormVersionId(20L);
        req.setStartDate(LocalDate.now());
        req.setStudentDeadline(LocalDate.now().plusDays(10));
        req.setClassDeadline(LocalDate.now().plusDays(17));
        req.setDeanDeadline(LocalDate.now().plusDays(24));
        req.setApplicationScope("Theo khoa");
        req.setApplicableDepartmentIds(List.of(1L, 2L));

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.existsByPeriodCode("DRL_HK1_2026")).thenReturn(false);
        when(semesterRepository.findById(10L)).thenReturn(Optional.of(semester));
        when(formVersionRepository.findById(20L)).thenReturn(Optional.of(formVersion));
        when(evaluationPeriodRepository.save(any(EvaluationPeriod.class))).thenReturn(period);
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));
        when(auditLogRepository.findByEvaluationPeriodIdOrderByCreatedAtDesc(100L)).thenReturn(List.of());

        EvaluationPeriodResponse created = service.createPeriod(1L, req);
        assertEquals("DRL_HK1_2026", created.getPeriodCode());

        EvaluationPeriodResponse updated = service.updatePeriod(1L, 100L, req);
        assertEquals("Theo khoa", updated.getApplicationScope());

        service.deletePeriod(1L, 100L);
        assertEquals(EvaluationPeriodStatus.VO_HIEU_HOA, period.getStatus());
    }

    @Test
    void open_Extend_And_ClosePeriod() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));
        when(evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO))
                .thenReturn(Optional.empty());
        when(evaluationPeriodRepository.save(any(EvaluationPeriod.class))).thenReturn(period);
        when(auditLogRepository.findByEvaluationPeriodIdOrderByCreatedAtDesc(100L)).thenReturn(List.of());
        when(userRepository.findByRoleIn(anyList())).thenReturn(List.of(admin));

        EvaluationPeriodResponse opened = service.activatePeriod(1L, 100L);
        assertEquals(EvaluationPeriodStatus.DANG_MO, opened.getStatus());
        assertTrue(semester.getIsActive());

        // Extend exception
        period.setExceptions("[{\"id\":\"old\",\"targetType\":\"CLASS\",\"targetId\":5}]");
        ExtendDeadlineRequest excReq = new ExtendDeadlineRequest();
        excReq.setExtendScope("EXCEPTION");
        excReq.setTargetType("CLASS");
        excReq.setTargetId(5L);
        excReq.setTargetName("IT1");
        excReq.setExceptionDeadline(LocalDate.now().plusDays(15));
        excReq.setReason("Special case");
        service.extendDeadline(1L, 100L, excReq);
        assertNotNull(period.getExceptions());

        // Extend global
        ExtendDeadlineRequest allReq = new ExtendDeadlineRequest();
        allReq.setExtendScope("ALL");
        allReq.setNewStudentDeadline(LocalDate.now().plusDays(12));
        allReq.setNewClassDeadline(LocalDate.now().plusDays(19));
        allReq.setNewDeanDeadline(LocalDate.now().plusDays(26));
        service.extendDeadline(1L, 100L, allReq);

        // Close period
        ScoreForm draftForm = new ScoreForm();
        draftForm.setId(55L);
        draftForm.setStatus(ScoreFormStatus.DRAFT);
        when(scoreFormRepository.findByEvaluationPeriodId(100L)).thenReturn(List.of(draftForm));

        EvaluationPeriodResponse closed = service.closePeriod(1L, 100L);
        assertEquals(EvaluationPeriodStatus.DA_DONG, closed.getStatus());
        assertEquals(ScoreFormStatus.EXPIRED, draftForm.getStatus());
        assertTrue(draftForm.getIsLocked());
    }

    @Test
    void createPeriod_whenOverlapsActivePeriod_throwsConflictAndDoesNotSave() {
        EvaluationPeriod activePeriod = EvaluationPeriod.builder()
                .id(200L)
                .periodCode("HK1_2026_ACTIVE")
                .semester(semester)
                .formVersion(formVersion)
                .applicationScope("Toàn trường")
                .startDate(LocalDate.of(2026, 12, 1))
                .studentDeadline(LocalDate.of(2026, 12, 15))
                .classDeadline(LocalDate.of(2026, 12, 22))
                .deanDeadline(LocalDate.of(2026, 12, 29))
                .submissionDeadline(LocalDate.of(2026, 12, 15))
                .status(EvaluationPeriodStatus.DANG_MO)
                .isLocked(false)
                .createdBy(admin)
                .build();

        EvaluationPeriodRequest overlapReq = new EvaluationPeriodRequest();
        overlapReq.setPeriodCode("OVERLAP_TEST_2026");
        overlapReq.setSemesterId(10L);
        overlapReq.setFormVersionId(20L);
        overlapReq.setApplicationScope("Toàn trường");
        overlapReq.setStartDate(LocalDate.of(2026, 12, 15));
        overlapReq.setStudentDeadline(LocalDate.of(2026, 12, 20));
        overlapReq.setClassDeadline(LocalDate.of(2026, 12, 24));
        overlapReq.setDeanDeadline(LocalDate.of(2026, 12, 26));

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.existsByPeriodCode("OVERLAP_TEST_2026")).thenReturn(false);
        when(semesterRepository.findById(10L)).thenReturn(Optional.of(semester));
        when(formVersionRepository.findById(20L)).thenReturn(Optional.of(formVersion));
        when(evaluationPeriodRepository.findByStatus(EvaluationPeriodStatus.DANG_MO)).thenReturn(List.of(activePeriod));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.createPeriod(1L, overlapReq));
        assertTrue(ex.getMessage().contains("409 CONFLICT"));
        assertTrue(ex.getMessage().contains("chồng lấn"));
        verify(evaluationPeriodRepository, never()).save(any(EvaluationPeriod.class));
    }

    @Test
    void createPeriod_whenNonOverlappingWithActivePeriod_succeeds() {
        EvaluationPeriod activePeriod = EvaluationPeriod.builder()
                .id(200L)
                .periodCode("HK1_2026_ACTIVE")
                .semester(semester)
                .formVersion(formVersion)
                .applicationScope("Toàn trường")
                .startDate(LocalDate.of(2026, 12, 1))
                .studentDeadline(LocalDate.of(2026, 12, 15))
                .classDeadline(LocalDate.of(2026, 12, 22))
                .deanDeadline(LocalDate.of(2026, 12, 29))
                .submissionDeadline(LocalDate.of(2026, 12, 15))
                .status(EvaluationPeriodStatus.DANG_MO)
                .build();

        EvaluationPeriodRequest futureReq = new EvaluationPeriodRequest();
        futureReq.setPeriodCode("HK2_2027_FUTURE");
        futureReq.setSemesterId(10L);
        futureReq.setFormVersionId(20L);
        futureReq.setApplicationScope("Toàn trường");
        futureReq.setStartDate(LocalDate.of(2027, 1, 5));
        futureReq.setStudentDeadline(LocalDate.of(2027, 1, 15));
        futureReq.setClassDeadline(LocalDate.of(2027, 1, 20));
        futureReq.setDeanDeadline(LocalDate.of(2027, 1, 25));

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.existsByPeriodCode("HK2_2027_FUTURE")).thenReturn(false);
        when(semesterRepository.findById(10L)).thenReturn(Optional.of(semester));
        when(formVersionRepository.findById(20L)).thenReturn(Optional.of(formVersion));
        when(evaluationPeriodRepository.findByStatus(EvaluationPeriodStatus.DANG_MO)).thenReturn(List.of(activePeriod));
        when(evaluationPeriodRepository.save(any(EvaluationPeriod.class))).thenReturn(period);
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));
        when(auditLogRepository.findByEvaluationPeriodIdOrderByCreatedAtDesc(100L)).thenReturn(List.of());

        EvaluationPeriodResponse created = service.createPeriod(1L, futureReq);
        assertNotNull(created);
        verify(evaluationPeriodRepository, times(1)).save(any(EvaluationPeriod.class));
    }

    @Test
    void updatePeriod_whenOverlapsActivePeriod_throwsConflictAndDoesNotSave() {
        EvaluationPeriod activePeriod = EvaluationPeriod.builder()
                .id(200L)
                .periodCode("HK1_2026_ACTIVE")
                .semester(semester)
                .formVersion(formVersion)
                .applicationScope("Toàn trường")
                .startDate(LocalDate.of(2026, 12, 1))
                .studentDeadline(LocalDate.of(2026, 12, 15))
                .classDeadline(LocalDate.of(2026, 12, 22))
                .deanDeadline(LocalDate.of(2026, 12, 29))
                .submissionDeadline(LocalDate.of(2026, 12, 15))
                .status(EvaluationPeriodStatus.DANG_MO)
                .build();

        EvaluationPeriodRequest overlapReq = new EvaluationPeriodRequest();
        overlapReq.setPeriodCode("DRL_HK1_2026");
        overlapReq.setSemesterId(10L);
        overlapReq.setFormVersionId(20L);
        overlapReq.setApplicationScope("Toàn trường");
        overlapReq.setStartDate(LocalDate.of(2026, 12, 15));
        overlapReq.setStudentDeadline(LocalDate.of(2026, 12, 20));
        overlapReq.setClassDeadline(LocalDate.of(2026, 12, 24));
        overlapReq.setDeanDeadline(LocalDate.of(2026, 12, 26));

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));
        when(semesterRepository.findById(10L)).thenReturn(Optional.of(semester));
        when(formVersionRepository.findById(20L)).thenReturn(Optional.of(formVersion));
        when(evaluationPeriodRepository.findByStatus(EvaluationPeriodStatus.DANG_MO)).thenReturn(List.of(activePeriod));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.updatePeriod(1L, 100L, overlapReq));
        assertTrue(ex.getMessage().contains("409 CONFLICT"));
        assertTrue(ex.getMessage().contains("chồng lấn"));
        verify(evaluationPeriodRepository, never()).save(any(EvaluationPeriod.class));
    }

    @Test
    void extendDeadline_onlyClassDeadlineExtended_succeedsWithoutChangingStudentOrDean() {
        LocalDate baseStart = LocalDate.now().minusDays(2);
        LocalDate studentDl = LocalDate.now().plusDays(5);
        LocalDate classDl = LocalDate.now().plusDays(11);
        LocalDate newClassDl = LocalDate.now().plusDays(12);
        LocalDate deanDl = LocalDate.now().plusDays(20);

        period.setStatus(EvaluationPeriodStatus.DANG_MO);
        period.setStartDate(baseStart);
        period.setStudentDeadline(studentDl);
        period.setSubmissionDeadline(studentDl);
        period.setClassDeadline(classDl);
        period.setDeanDeadline(deanDl);

        ExtendDeadlineRequest req = new ExtendDeadlineRequest();
        req.setExtendScope("ALL");
        req.setNewStudentDeadline(studentDl); // unchanged
        req.setNewClassDeadline(newClassDl);  // extended by 1 day
        req.setNewDeanDeadline(deanDl);       // unchanged

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));
        when(evaluationPeriodRepository.save(any(EvaluationPeriod.class))).thenReturn(period);
        when(auditLogRepository.findByEvaluationPeriodIdOrderByCreatedAtDesc(100L)).thenReturn(List.of());
        when(userRepository.findByRoleIn(anyList())).thenReturn(List.of(admin));

        EvaluationPeriodResponse resp = service.extendDeadline(1L, 100L, req);

        assertEquals(studentDl, resp.getStudentDeadline());
        assertEquals(newClassDl, resp.getClassDeadline());
        assertEquals(deanDl, resp.getDeanDeadline());
        verify(evaluationPeriodRepository, times(1)).save(period);
    }

    @Test
    void extendDeadline_noDeadlineChanged_throwsException() {
        LocalDate baseStart = LocalDate.now().minusDays(2);
        LocalDate studentDl = LocalDate.now().plusDays(5);
        LocalDate classDl = LocalDate.now().plusDays(11);
        LocalDate deanDl = LocalDate.now().plusDays(20);

        period.setStatus(EvaluationPeriodStatus.DANG_MO);
        period.setStartDate(baseStart);
        period.setStudentDeadline(studentDl);
        period.setSubmissionDeadline(studentDl);
        period.setClassDeadline(classDl);
        period.setDeanDeadline(deanDl);

        ExtendDeadlineRequest req = new ExtendDeadlineRequest();
        req.setExtendScope("ALL");
        req.setNewStudentDeadline(studentDl);
        req.setNewClassDeadline(classDl);
        req.setNewDeanDeadline(deanDl);

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.extendDeadline(1L, 100L, req));
        assertTrue(ex.getMessage().contains("ít nhất một mốc thời hạn"));
        verify(evaluationPeriodRepository, never()).save(any(EvaluationPeriod.class));
    }

    @Test
    void extendDeadline_classDeadlineAfterDeanDeadline_throwsTimelineOrderError() {
        LocalDate baseStart = LocalDate.now().minusDays(2);
        LocalDate studentDl = LocalDate.now().plusDays(5);
        LocalDate classDl = LocalDate.now().plusDays(11);
        LocalDate deanDl = LocalDate.now().plusDays(20);

        period.setStatus(EvaluationPeriodStatus.DANG_MO);
        period.setStartDate(baseStart);
        period.setStudentDeadline(studentDl);
        period.setSubmissionDeadline(studentDl);
        period.setClassDeadline(classDl);
        period.setDeanDeadline(deanDl);

        ExtendDeadlineRequest req = new ExtendDeadlineRequest();
        req.setExtendScope("ALL");
        req.setNewStudentDeadline(studentDl);
        req.setNewClassDeadline(deanDl.plusDays(1)); // exceeds deanDeadline
        req.setNewDeanDeadline(deanDl);

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.extendDeadline(1L, 100L, req));
        assertTrue(ex.getMessage().contains("phải sau hạn thẩm định của lớp"));
        verify(evaluationPeriodRepository, never()).save(any(EvaluationPeriod.class));
    }

    @Test
    void extendDeadline_classDeadlineShortened_throwsError() {
        LocalDate baseStart = LocalDate.now().minusDays(2);
        LocalDate studentDl = LocalDate.now().plusDays(5);
        LocalDate classDl = LocalDate.now().plusDays(11);
        LocalDate deanDl = LocalDate.now().plusDays(20);

        period.setStatus(EvaluationPeriodStatus.DANG_MO);
        period.setStartDate(baseStart);
        period.setStudentDeadline(studentDl);
        period.setSubmissionDeadline(studentDl);
        period.setClassDeadline(classDl);
        period.setDeanDeadline(deanDl);

        ExtendDeadlineRequest req = new ExtendDeadlineRequest();
        req.setExtendScope("ALL");
        req.setNewStudentDeadline(studentDl);
        req.setNewClassDeadline(classDl.minusDays(2)); // shortened
        req.setNewDeanDeadline(deanDl);

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.extendDeadline(1L, 100L, req));
        assertTrue(ex.getMessage().contains("không được sớm hơn hạn hiện tại"));
        verify(evaluationPeriodRepository, never()).save(any(EvaluationPeriod.class));
    }

    @Test
    void extendDeadline_onlyDeanDeadlineExtended_succeedsWithoutChangingStudentOrClass() {
        LocalDate baseStart = LocalDate.now().minusDays(10);
        LocalDate studentDl = LocalDate.now().minusDays(2); // already passed, kept unchanged
        LocalDate classDl = LocalDate.now().plusDays(5);    // kept unchanged
        LocalDate deanDl = LocalDate.now().plusDays(12);
        LocalDate newDeanDl = LocalDate.now().plusDays(13); // extended by 1 day

        period.setStatus(EvaluationPeriodStatus.DANG_MO);
        period.setStartDate(baseStart);
        period.setStudentDeadline(studentDl);
        period.setSubmissionDeadline(studentDl);
        period.setClassDeadline(classDl);
        period.setDeanDeadline(deanDl);

        ExtendDeadlineRequest req = new ExtendDeadlineRequest();
        req.setExtendScope("ALL");
        req.setNewStudentDeadline(studentDl); // unchanged
        req.setNewClassDeadline(classDl);     // unchanged
        req.setNewDeanDeadline(newDeanDl);    // extended by 1 day

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));
        when(evaluationPeriodRepository.save(any(EvaluationPeriod.class))).thenReturn(period);
        when(auditLogRepository.findByEvaluationPeriodIdOrderByCreatedAtDesc(100L)).thenReturn(List.of());
        when(userRepository.findByRoleIn(anyList())).thenReturn(List.of(admin));

        EvaluationPeriodResponse resp = service.extendDeadline(1L, 100L, req);

        assertEquals(studentDl, resp.getStudentDeadline());
        assertEquals(classDl, resp.getClassDeadline());
        assertEquals(newDeanDl, resp.getDeanDeadline());
        verify(evaluationPeriodRepository, times(1)).save(period);
    }

    @Test
    void extendDeadline_deanDeadlineShortened_throwsError() {
        LocalDate baseStart = LocalDate.now().minusDays(2);
        LocalDate studentDl = LocalDate.now().plusDays(5);
        LocalDate classDl = LocalDate.now().plusDays(11);
        LocalDate deanDl = LocalDate.now().plusDays(20);

        period.setStatus(EvaluationPeriodStatus.DANG_MO);
        period.setStartDate(baseStart);
        period.setStudentDeadline(studentDl);
        period.setSubmissionDeadline(studentDl);
        period.setClassDeadline(classDl);
        period.setDeanDeadline(deanDl);

        ExtendDeadlineRequest req = new ExtendDeadlineRequest();
        req.setExtendScope("ALL");
        req.setNewStudentDeadline(studentDl);
        req.setNewClassDeadline(classDl);
        req.setNewDeanDeadline(deanDl.minusDays(2)); // shortened

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.extendDeadline(1L, 100L, req));
        assertTrue(ex.getMessage().contains("không được sớm hơn hạn hiện tại"));
        verify(evaluationPeriodRepository, never()).save(any(EvaluationPeriod.class));
    }

    @Test
    void extendDeadline_deanDeadlineNotInFuture_throwsError() {
        LocalDate baseStart = LocalDate.now().minusDays(15);
        LocalDate studentDl = LocalDate.now().minusDays(10);
        LocalDate classDl = LocalDate.now().minusDays(5);
        LocalDate deanDl = LocalDate.now().minusDays(2);

        period.setStatus(EvaluationPeriodStatus.DANG_MO);
        period.setStartDate(baseStart);
        period.setStudentDeadline(studentDl);
        period.setSubmissionDeadline(studentDl);
        period.setClassDeadline(classDl);
        period.setDeanDeadline(deanDl);

        ExtendDeadlineRequest req = new ExtendDeadlineRequest();
        req.setExtendScope("ALL");
        req.setNewStudentDeadline(studentDl);
        req.setNewClassDeadline(classDl);
        req.setNewDeanDeadline(LocalDate.now()); // today, not in future

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> service.extendDeadline(1L, 100L, req));
        assertTrue(ex.getMessage().contains("phải ở tương lai"));
        verify(evaluationPeriodRepository, never()).save(any(EvaluationPeriod.class));
    }

    @Test
    void searchPeriods_byDepartmentNameAndThenReset_returnsFilteredThenFullList() {
        Department cntt = new Department();
        cntt.setId(7L);
        cntt.setDeptCode("CNTT");
        cntt.setDeptName("Khoa Công nghệ Thông tin");

        EvaluationPeriod p1 = EvaluationPeriod.builder()
                .id(101L).periodCode("P_ALL_1").semester(semester).formVersion(formVersion)
                .applicationScope("Toàn trường").status(EvaluationPeriodStatus.DANG_MO).build();
        EvaluationPeriod p2 = EvaluationPeriod.builder()
                .id(102L).periodCode("P_CNTT").semester(semester).formVersion(formVersion)
                .applicationScope("Theo khoa").applicableDepartments("7").status(EvaluationPeriodStatus.CHUA_MO).build();
        EvaluationPeriod p3 = EvaluationPeriod.builder()
                .id(103L).periodCode("P_ALL_2").semester(semester).formVersion(formVersion)
                .applicationScope("Toàn trường").status(EvaluationPeriodStatus.VO_HIEU_HOA).build();

        when(evaluationPeriodRepository.searchPeriods("%công nghệ thông tin%", null, null)).thenReturn(List.of());
        when(departmentRepository.findAll()).thenReturn(List.of(cntt));
        when(departmentRepository.findAllById(List.of(7L))).thenReturn(List.of(cntt));
        when(evaluationPeriodRepository.searchPeriods(null, null, null)).thenReturn(List.of(p1, p2, p3));

        List<EvaluationPeriodResponse> filtered = service.searchPeriods("công nghệ thông tin", null, null);
        assertEquals(1, filtered.size());
        assertEquals("P_CNTT", filtered.get(0).getPeriodCode());

        List<EvaluationPeriodResponse> resetList = service.searchPeriods(null, null, null);
        assertEquals(3, resetList.size());
    }

    @Test
    void closePeriod_recordsSisSyncStatusAckCodeAndAuditLog() {
        period.setStatus(EvaluationPeriodStatus.DANG_MO);
        ScoreForm draftForm = new ScoreForm();
        draftForm.setId(77L);
        draftForm.setStatus(ScoreFormStatus.DRAFT);

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(evaluationPeriodRepository.findById(100L)).thenReturn(Optional.of(period));
        when(evaluationPeriodRepository.save(any(EvaluationPeriod.class))).thenReturn(period);
        when(scoreFormRepository.findByEvaluationPeriodId(100L)).thenReturn(List.of(draftForm));
        when(auditLogRepository.findByEvaluationPeriodIdOrderByCreatedAtDesc(100L)).thenReturn(List.of());
        when(userRepository.findByRoleIn(anyList())).thenReturn(List.of(admin));

        EvaluationPeriodResponse closed = service.closePeriod(1L, 100L);

        assertEquals(EvaluationPeriodStatus.DA_DONG, closed.getStatus());
        assertEquals("SUCCESS", closed.getSisSyncStatus());
        assertNotNull(closed.getSisSyncAckCode());
        assertTrue(closed.getSisSyncAckCode().startsWith("SIS-ACK-"));
        assertNotNull(closed.getSisSyncedAt());
        assertEquals(1, closed.getSisSyncedRecords());
        assertNotNull(closed.getSisSyncMessage());
        assertTrue(closed.getSisSyncMessage().contains(closed.getSisSyncAckCode()));

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository, times(2)).save(auditCaptor.capture());
        List<AuditLog> savedLogs = auditCaptor.getAllValues();
        assertTrue(savedLogs.stream().anyMatch(l -> "CLOSE_PERIOD".equals(l.getAction()) && l.getNote().contains(closed.getSisSyncAckCode())));
        assertTrue(savedLogs.stream().anyMatch(l -> "SIS_SYNC".equals(l.getAction()) && "SUCCESS".equals(l.getToStatus()) && l.getNote().contains(closed.getSisSyncAckCode())));
    }
}
