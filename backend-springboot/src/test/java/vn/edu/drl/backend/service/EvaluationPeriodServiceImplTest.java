package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
}
