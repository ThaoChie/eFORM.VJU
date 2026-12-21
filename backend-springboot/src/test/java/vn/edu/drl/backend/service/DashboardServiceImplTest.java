package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.response.dashboard.AdminDashboardResponse;
import vn.edu.drl.backend.dto.response.dashboard.ClassLeaderDashboardResponse;
import vn.edu.drl.backend.dto.response.dashboard.DeanDashboardResponse;
import vn.edu.drl.backend.dto.response.dashboard.StudentDashboardResponse;
import vn.edu.drl.backend.enu.EvaluationPeriodStatus;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.impl.DashboardServiceImpl;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

    @Mock private UserRepository userRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private ClassRepository classRepository;
    @Mock private SemesterRepository semesterRepository;
    @Mock private FormVersionRepository formVersionRepository;
    @Mock private ScoreFormRepository scoreFormRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private EvaluationPeriodRepository evaluationPeriodRepository;

    @InjectMocks
    private DashboardServiceImpl service;

    @Test
    void getAdminDashboard_ReturnsProgressAndWarnings() {
        Department d = new Department();
        d.setId(1L);
        d.setDeptName("CNTT");
        d.setStatus(1);

        ClassEntity c = new ClassEntity();
        c.setId(10L);
        c.setClassCode("IT1");
        c.setStatus(1);

        User leader = new User();
        leader.setId(2L);
        leader.setRole(Role.CLASS_LEADER);
        leader.setClassEntity(c);

        when(userRepository.countByRoleInAndStatus(anyList(), eq(1))).thenReturn(20L);
        when(scoreFormRepository.countByStatus(ScoreFormStatus.DEAN_APPROVED)).thenReturn(10L);
        when(scoreFormRepository.countByStatusIn(anyList())).thenReturn(5L);
        when(classRepository.findAll()).thenReturn(List.of(c));
        when(departmentRepository.findAll()).thenReturn(List.of(d));
        when(userRepository.findByRoleIn(anyList())).thenReturn(List.of(leader));
        when(userRepository.countStudentsByDepartmentGrouped(anyList()))
                .thenReturn(List.<Object[]>of(new Object[]{1L, 20L}));
        when(scoreFormRepository.countFormsByDepartmentAndStatusGrouped())
                .thenReturn(List.<Object[]>of(new Object[]{1L, ScoreFormStatus.DEAN_APPROVED, 10L}));

        AdminDashboardResponse res = service.getAdminDashboard();
        assertEquals(20L, res.getTotalStudents());
        assertEquals(50.0, res.getCompletionRate());
        assertFalse(res.getWarnings().isEmpty());
        assertEquals(1, res.getDepartmentProgress().size());
    }

    @Test
    void getDeanDashboard_ReturnsClassProgress() {
        Department d = new Department();
        d.setId(1L);
        d.setDeptName("CNTT");
        User dean = new User();
        dean.setId(1L);
        dean.setDepartment(d);

        ClassEntity c = new ClassEntity();
        c.setId(10L);
        c.setClassCode("IT1");
        c.setClassName("IT 1");

        User student = new User();
        student.setId(5L);
        student.setFullName("SV");
        student.setUserCode("SV01");
        student.setClassEntity(c);

        ScoreForm sf = new ScoreForm();
        sf.setId(100L);
        sf.setStudent(student);
        sf.setStatus(ScoreFormStatus.CLASS_APPROVED);

        when(userRepository.findById(1L)).thenReturn(Optional.of(dean));
        when(semesterRepository.findByIsActiveTrue()).thenReturn(Optional.empty());
        when(userRepository.countByDepartmentIdAndRoleIn(eq(1L), anyList())).thenReturn(10L);
        when(scoreFormRepository.countByStatusAndStudentDepartmentId(ScoreFormStatus.CLASS_APPROVED, 1L)).thenReturn(1L);
        when(scoreFormRepository.countByStatusAndStudentDepartmentId(ScoreFormStatus.DEAN_APPROVED, 1L)).thenReturn(5L);
        when(scoreFormRepository.findByStudentDepartmentIdAndStatusWithStudentAndClass(1L, ScoreFormStatus.CLASS_APPROVED))
                .thenReturn(List.of(sf));
        when(userRepository.countStudentsByClassGrouped(anyList()))
                .thenReturn(List.<Object[]>of(new Object[]{10L, 10L}));
        when(scoreFormRepository.countFormsByClassAndStatusGrouped())
                .thenReturn(List.<Object[]>of(new Object[]{10L, ScoreFormStatus.DEAN_APPROVED, 5L}));
        when(classRepository.findByDepartmentId(1L)).thenReturn(List.of(c));

        DeanDashboardResponse res = service.getDeanDashboard(1L);
        assertEquals("CNTT", res.getDepartmentName());
        assertEquals(1, res.getClassesProgress().size());
    }

    @Test
    void getClassLeaderDashboard_CoversAllStatusesAndRanks() {
        ClassEntity c = new ClassEntity();
        c.setId(10L);
        c.setClassCode("IT1");
        c.setClassName("IT 1");
        User leader = new User();
        leader.setId(1L);
        leader.setClassEntity(c);

        User s1 = new User(); s1.setId(1L); s1.setUserCode("SV1"); s1.setFullName("S1");
        User s2 = new User(); s2.setId(2L); s2.setUserCode("SV2"); s2.setFullName("S2");
        User s3 = new User(); s3.setId(3L); s3.setUserCode("SV3"); s3.setFullName("S3");
        User s4 = new User(); s4.setId(4L); s4.setUserCode("SV4"); s4.setFullName("S4");
        User s5 = new User(); s5.setId(5L); s5.setUserCode("SV5"); s5.setFullName("S5");

        ScoreForm f1 = new ScoreForm(); f1.setStudent(s1); f1.setStatus(ScoreFormStatus.DRAFT); f1.setStudentTotal(new BigDecimal("95"));
        ScoreForm f2 = new ScoreForm(); f2.setStudent(s2); f2.setStatus(ScoreFormStatus.SUBMITTED); f2.setStudentTotal(new BigDecimal("82"));
        ScoreForm f3 = new ScoreForm(); f3.setStudent(s3); f3.setStatus(ScoreFormStatus.CLASS_APPROVED); f3.setClassTotal(new BigDecimal("70"));
        ScoreForm f4 = new ScoreForm(); f4.setStudent(s4); f4.setStatus(ScoreFormStatus.DEAN_APPROVED); f4.setFinalTotal(new BigDecimal("55"));
        ScoreForm f5 = new ScoreForm(); f5.setStudent(s5); f5.setStatus(ScoreFormStatus.REJECTED); f5.setStudentTotal(new BigDecimal("30"));

        when(userRepository.findById(1L)).thenReturn(Optional.of(leader));
        when(userRepository.findByClassEntityIdOrderByUserCodeAsc(10L)).thenReturn(List.of(s1, s2, s3, s4, s5));
        when(scoreFormRepository.findByStudentClassEntityIdWithStudentAndClass(10L)).thenReturn(List.of(f1, f2, f3, f4, f5));

        ClassLeaderDashboardResponse res = service.getClassLeaderDashboard(1L);
        assertEquals(5, res.getTotalStudents());
        assertEquals(1, res.getCompletedCount());
        assertEquals(6, res.getRankingDistribution().size());
        // BUS-CLS01-02: Average only on forms with classTotal/finalTotal (70 and 55 -> avg 62.5)
        assertEquals(62.5, res.getAverageScore());

        // Missing classEntity must throw AccessDeniedException (403 FORBIDDEN_SCOPE)
        User unassignedLeader = new User();
        unassignedLeader.setId(99L);
        unassignedLeader.setRole(Role.CLASS_LEADER);
        when(userRepository.findById(99L)).thenReturn(Optional.of(unassignedLeader));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.getClassLeaderDashboard(99L));
    }

    @Test
    void getStudentDashboard_ActiveAndClosedPeriod() {
        ClassEntity c = new ClassEntity();
        c.setId(10L);
        User student = new User();
        student.setId(1L);
        student.setFullName("SV");
        student.setRole(Role.CLASS_LEADER);
        student.setClassEntity(c);
        student.setSignatureSpecimenUrl("sig");

        Semester sem = new Semester();
        sem.setId(1L);
        sem.setSemesterName("HK1");
        sem.setAcademicYear("2026-2027");

        FormVersion fv = new FormVersion();
        fv.setFormName("DRL");
        fv.setVersionNo("1.0");

        EvaluationPeriod active = new EvaluationPeriod();
        active.setId(5L);
        active.setStatus(EvaluationPeriodStatus.DANG_MO);
        active.setSemester(sem);
        active.setFormVersion(fv);
        active.setStudentDeadline(LocalDate.now().plusDays(5));

        ScoreForm sf = new ScoreForm();
        sf.setId(99L);
        sf.setStatus(ScoreFormStatus.DEAN_APPROVED);
        sf.setFinalTotal(new BigDecimal("90"));
        sf.setRanking("Xuất sắc");

        Notification n = new Notification();
        n.setId(1L);
        n.setTitle("Hi");
        n.setContent("Body");
        n.setCreatedAt(Instant.now());

        when(userRepository.findById(1L)).thenReturn(Optional.of(student));
        when(scoreFormRepository.findByStudentClassEntityIdAndStatus(10L, ScoreFormStatus.SUBMITTED))
                .thenReturn(List.of(sf));
        when(evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO))
                .thenReturn(Optional.of(active));
        when(scoreFormRepository.findByStudentIdAndSemesterId(1L, 1L)).thenReturn(Optional.of(sf));
        when(notificationRepository.findByUserIdOrderByCreatedAtDesc(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(n)));

        StudentDashboardResponse res = service.getStudentDashboard(1L);
        assertTrue(res.isCanCompose());
        assertTrue(res.isLeader());
        assertEquals(3, res.getMyForm().getCurrentStep());

        // Closed period branch
        when(evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO))
                .thenReturn(Optional.empty());
        active.setStatus(EvaluationPeriodStatus.DA_DONG);
        when(evaluationPeriodRepository.findTopByOrderByCreatedAtDesc()).thenReturn(Optional.of(active));
        StudentDashboardResponse closedRes = service.getStudentDashboard(1L);
        assertFalse(closedRes.isCanCompose());
    }
}
