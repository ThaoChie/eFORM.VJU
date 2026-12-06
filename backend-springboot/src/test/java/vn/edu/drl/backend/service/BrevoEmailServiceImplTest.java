package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.model.EvaluationPeriod;
import vn.edu.drl.backend.model.ScoreForm;
import vn.edu.drl.backend.model.Semester;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.impl.BrevoEmailDispatcher;
import vn.edu.drl.backend.service.impl.BrevoEmailServiceImpl;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BrevoEmailServiceImplTest {

    @Mock
    private BrevoEmailDispatcher dispatcher;

    @InjectMocks
    private BrevoEmailServiceImpl service;

    private User student;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "appBaseUrl", "https://e-form-vju-staging.vercel.app///");
        student = new User();
        student.setId(1L);
        student.setFullName("Nguyen Van A");
        student.setEmail("sv@vju.ac.vn");
        student.setRole(Role.STUDENT);
        student.setEmailRemindersEnabled(true);
        student.setEmailClassUpdatesEnabled(true);
    }

    @Test
    void allEmailMethods_DispatchExpectedTemplates() {
        service.sendAccountCreatedEmail(student, "temp123");
        service.sendPasswordResetEmail(student, "123456", "tok");
        service.sendSignaturePermissionEmail(student, Instant.now());

        Semester sem = new Semester();
        sem.setSemesterName("HK1");
        sem.setAcademicYear("2026-2027");
        EvaluationPeriod period = new EvaluationPeriod();
        period.setSemester(sem);
        period.setSubmissionDeadline(LocalDate.of(2026, 12, 31));
        service.sendNewEvaluationPeriodEmail(List.of(student), period);

        ScoreForm form = new ScoreForm();
        form.setId(10L);
        form.setStudent(student);
        form.setSemester(sem);
        form.setFinalTotal(new BigDecimal("88"));
        form.setRanking("Tốt");

        service.sendFormRejectedEmail(form, "Khoa", "Thiếu minh chứng");
        service.sendOfficialResultEmail(form, "pdf".getBytes(), "sha256hex");
        service.sendClassLeaderDeadlineReminder(student, "VJU-IT1", List.of("SV 1"));
        service.sendClassLeaderFormRejectedNotice(student, "VJU-IT1", "SV 1", "SV001", "Lý do");
        service.sendDeanDeadlineReminder(student, "Khoa CNTT", 5);

        verify(dispatcher, times(9)).sendEmailRawAsync(
                eq("sv@vju.ac.vn"), any(), anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void optedOutOrNullUsers_AreSkipped() {
        ReflectionTestUtils.setField(service, "appBaseUrl", "http://localhost:5173");
        student.setEmailRemindersEnabled(false);
        student.setEmailClassUpdatesEnabled(false);

        service.sendAccountCreatedEmail(null, "p");
        service.sendPasswordResetEmail(null, "1", "t");
        service.sendSignaturePermissionEmail(null, null);
        service.sendNewEvaluationPeriodEmail(List.of(student), new EvaluationPeriod());
        service.sendFormRejectedEmail(null, "Lớp", "r");
        service.sendOfficialResultEmail(null, null, null);
        service.sendClassLeaderDeadlineReminder(student, "C", List.of());
        service.sendClassLeaderFormRejectedNotice(student, "C", "S", "SC", "R");
        service.sendDeanDeadlineReminder(student, "D", 1);

        verifyNoInteractions(dispatcher);
    }
}
