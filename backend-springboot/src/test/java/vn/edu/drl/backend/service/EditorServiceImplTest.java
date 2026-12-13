package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.request.SaveDraftRequest;
import vn.edu.drl.backend.dto.request.SubmitFormRequest;
import vn.edu.drl.backend.dto.response.EditorFormResponse;
import vn.edu.drl.backend.dto.response.StudentHistoryResponse;
import vn.edu.drl.backend.enu.EvaluationPeriodStatus;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.impl.EditorServiceImpl;
import vn.edu.drl.backend.service.interfaces.AuditService;
import vn.edu.drl.backend.service.interfaces.NotificationService;
import vn.edu.drl.backend.service.interfaces.StorageService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EditorServiceImplTest {

    @Mock private ScoreFormRepository scoreFormRepository;
    @Mock private ScoreFormDetailRepository scoreFormDetailRepository;
    @Mock private SemesterRepository semesterRepository;
    @Mock private FormVersionRepository formVersionRepository;
    @Mock private CriteriaRepository criteriaRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuditService auditService;
    @Mock private AuditLogRepository auditLogRepository;
    @Mock private StorageService storageService;
    @Mock private SignatureLogRepository signatureLogRepository;
    @Mock private NotificationService notificationService;
    @Mock private EvaluationPeriodRepository evaluationPeriodRepository;

    @InjectMocks
    private EditorServiceImpl service;

    private User student;
    private Semester semester;
    private EvaluationPeriod period;
    private ScoreForm form;
    private Criteria criteria;
    private ScoreFormDetail detail;

    @BeforeEach
    void setUp() {
        ClassEntity cls = new ClassEntity();
        cls.setId(5L);
        cls.setClassName("IT1");

        student = new User();
        student.setId(1L);
        student.setFullName("Nguyen Van A");
        student.setUserCode("SV001");
        student.setClassEntity(cls);

        semester = new Semester();
        semester.setId(10L);
        semester.setSemesterName("HK1");
        semester.setAcademicYear("2026-2027");

        FormVersion fv = new FormVersion();
        fv.setId(20L);
        fv.setFormCode("DRL");
        fv.setVersionNo("v1.0");

        period = new EvaluationPeriod();
        period.setId(30L);
        period.setSemester(semester);
        period.setFormVersion(fv);
        period.setStatus(EvaluationPeriodStatus.DANG_MO);
        period.setStudentDeadline(LocalDate.now().plusDays(5));

        form = new ScoreForm();
        form.setId(100L);
        form.setStudent(student);
        form.setSemester(semester);
        form.setFormVersion(fv);
        form.setEvaluationPeriod(period);
        form.setStatus(ScoreFormStatus.DRAFT);
        form.setIsLocked(false);
        form.setStudentTotal(BigDecimal.ZERO);

        criteria = new Criteria();
        criteria.setId(50L);
        criteria.setCriteriaCode("C1");
        criteria.setMaxScore(new BigDecimal("20"));
        criteria.setRequiresProof(false);

        detail = new ScoreFormDetail();
        detail.setId(200L);
        detail.setScoreForm(form);
        detail.setCriteria(criteria);
        detail.setStudentScore(new BigDecimal("15"));
    }

    @Test
    void getMyFormByIdAndHistory() {
        when(scoreFormRepository.findById(100L)).thenReturn(Optional.of(form));
        when(scoreFormDetailRepository.findByScoreFormIdWithCriteria(100L)).thenReturn(List.of(detail));
        when(signatureLogRepository.findByScoreFormId(100L)).thenReturn(List.of());

        EditorFormResponse res = service.getMyFormById(1L, 100L);
        assertEquals(100L, res.getScoreFormId());

        assertThrows(RuntimeException.class, () -> service.getMyFormById(999L, 100L));

        form.setFinalTotal(new BigDecimal("92"));
        ScoreForm f2 = new ScoreForm(); f2.setId(101L); f2.setStudentTotal(new BigDecimal("82")); f2.setStatus(ScoreFormStatus.SUBMITTED);
        ScoreForm f3 = new ScoreForm(); f3.setId(102L); f3.setStudentTotal(new BigDecimal("70")); f3.setStatus(ScoreFormStatus.CLASS_APPROVED);
        ScoreForm f4 = new ScoreForm(); f4.setId(103L); f4.setStudentTotal(new BigDecimal("55")); f4.setStatus(ScoreFormStatus.DRAFT);
        ScoreForm f5 = new ScoreForm(); f5.setId(104L); f5.setStudentTotal(new BigDecimal("40")); f5.setStatus(ScoreFormStatus.REJECTED);
        ScoreForm f6 = new ScoreForm(); f6.setId(105L); f6.setStudentTotal(new BigDecimal("20")); f6.setStatus(ScoreFormStatus.EXPIRED);
        when(scoreFormRepository.findByStudentIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(form, f2, f3, f4, f5, f6));
        List<StudentHistoryResponse> hist = service.getMyHistory(1L);
        assertEquals(6, hist.size());
        assertEquals("Xuất sắc", hist.get(0).getRanking());

        // REJECTED form with AuditLog & SignatureLogs
        form.setStatus(ScoreFormStatus.REJECTED);
        AuditLog al = new AuditLog();
        al.setAction("REJECT");
        al.setUser(student);
        al.setNote("Missing proof");
        al.setCreatedAt(java.time.Instant.now());
        when(auditLogRepository.findByScoreFormIdOrderByCreatedAtDesc(100L)).thenReturn(List.of(al));
        SignatureLog sl1 = new SignatureLog(); sl1.setSignOrder(1); sl1.setSignatureImgUrl("data:image/png;base64,AAA"); sl1.setIsRevoked(false);
        SignatureLog sl2 = new SignatureLog(); sl2.setSignOrder(2); sl2.setSignatureImgUrl("data:image/png;base64,BBB"); sl2.setSigner(student); sl2.setIsRevoked(false);
        SignatureLog sl3 = new SignatureLog(); sl3.setSignOrder(3); sl3.setSignatureImgUrl("data:image/png;base64,CCC"); sl3.setSigner(student); sl3.setIsRevoked(false);
        when(signatureLogRepository.findByScoreFormId(100L)).thenReturn(List.of(sl1, sl2, sl3));
        EditorFormResponse rejResp = service.getMyFormById(1L, 100L);
        assertNotNull(rejResp.getStudentSignature());
    }

    @Test
    void getMyForm_NewAndClosedPeriod() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(student));
        when(semesterRepository.findById(10L)).thenReturn(Optional.of(semester));
        when(scoreFormRepository.findByStudentIdAndSemesterId(1L, 10L)).thenReturn(Optional.empty());
        when(evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO))
                .thenReturn(Optional.of(period));
        when(scoreFormRepository.save(any(ScoreForm.class))).thenReturn(form);
        when(criteriaRepository.findBySemesterId(10L)).thenReturn(List.of(criteria));
        when(scoreFormDetailRepository.findByScoreFormIdWithCriteria(100L)).thenReturn(List.of(detail));
        when(signatureLogRepository.findByScoreFormId(100L)).thenReturn(List.of());

        EditorFormResponse created = service.getMyForm(1L, 10L);
        assertNotNull(created);

        // Closed period with existing form -> read-only
        when(evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO))
                .thenReturn(Optional.empty());
        when(scoreFormRepository.findByStudentIdAndSemesterId(1L, 10L)).thenReturn(Optional.of(form));
        when(scoreFormDetailRepository.findByScoreFormId(100L)).thenReturn(List.of(detail));

        EditorFormResponse readOnly = service.getMyForm(1L, 10L);
        assertTrue(readOnly.getIsReadOnly());

        // Expired period with exception for classId=5
        period.setStudentDeadline(LocalDate.now().minusDays(2));
        period.setExceptions("[{\"targetType\":\"CLASS\",\"targetId\":5}]");
        when(evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO))
                .thenReturn(Optional.of(period));
        EditorFormResponse withException = service.getMyForm(1L, 10L);
        assertFalse(Boolean.TRUE.equals(withException.getIsExpired()));

        // Expired without exception -> readOnly
        period.setExceptions(null);
        EditorFormResponse expiredResp = service.getMyForm(1L, 10L);
        assertTrue(Boolean.TRUE.equals(expiredResp.getIsExpired()));
    }

    @Test
    void saveDraft_UploadProof_SubmitAndSign_CancelDraft() throws Exception {
        when(scoreFormRepository.findByStudentIdAndSemesterId(1L, 10L)).thenReturn(Optional.of(form));
        when(evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO))
                .thenReturn(Optional.of(period));
        when(scoreFormDetailRepository.findByScoreFormIdWithCriteria(100L)).thenReturn(List.of(detail));

        SaveDraftRequest draftReq = new SaveDraftRequest();
        draftReq.setSemesterId(10L);
        SaveDraftRequest.DraftDetail dd = new SaveDraftRequest.DraftDetail();
        dd.setCriteriaId(50L);
        dd.setStudentScore(new BigDecimal("18"));
        dd.setProofUrl("proof.png");
        draftReq.setDetails(List.of(dd));

        service.saveDraft(1L, draftReq);
        assertEquals(new BigDecimal("18"), form.getStudentTotal());

        // Upload proof
        MockMultipartFile file = new MockMultipartFile("file", "p.png", "image/png", "img".getBytes());
        when(storageService.uploadFile(file, "proofs")).thenReturn("stored.png");
        assertEquals("stored.png", service.uploadProof(1L, 10L, file));

        MockMultipartFile badFile = new MockMultipartFile("file", "p.exe", "application/octet-stream", "x".getBytes());
        assertThrows(RuntimeException.class, () -> service.uploadProof(1L, 10L, badFile));

        // Submit and sign
        User leader = new User();
        leader.setId(2L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(student));
        when(userRepository.getReferenceById(1L)).thenReturn(student);
        when(userRepository.findByClassEntityIdAndRole(5L, Role.CLASS_LEADER)).thenReturn(List.of(leader));

        SubmitFormRequest submitReq = new SubmitFormRequest();
        submitReq.setSemesterId(10L);
        submitReq.setSignatureBase64("data:image/png;base64,AAA");
        service.submitAndSign(1L, submitReq, "127.0.0.1");

        assertEquals(ScoreFormStatus.SUBMITTED, form.getStatus());
        verify(auditService).log(eq(100L), eq(1L), eq("SUBMIT"), eq("DRAFT"), eq("SUBMITTED"), anyString());
        verify(notificationService).createNotification(eq(2L), anyString(), anyString(), any(), anyString());

        // Cancel draft
        form.setStatus(ScoreFormStatus.DRAFT);
        service.cancelDraft(1L, 10L);
        verify(scoreFormDetailRepository).deleteByScoreFormId(100L);
        verify(scoreFormRepository).delete(form);

        // Score out of bounds in saveDraft
        draftReq.getDetails().get(0).setStudentScore(new BigDecimal("999"));
        assertThrows(RuntimeException.class, () -> service.saveDraft(1L, draftReq));

        // Submit missing required proof
        draftReq.getDetails().get(0).setStudentScore(new BigDecimal("10"));
        criteria.setRequiresProof(true);
        detail.setProofUrl(null);
        assertThrows(RuntimeException.class, () -> service.submitAndSign(1L, submitReq, "127.0.0.1"));

        // Proof access security: block path traversal & other student's proof
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.getProofBytes(1L, "../secret.txt"));

        detail.setProofUrl("/api/v1/editor/proofs/stored.png");
        User outsider = new User();
        outsider.setId(999L);
        outsider.setRole(Role.STUDENT);
        when(userRepository.findById(999L)).thenReturn(Optional.of(outsider));
        when(scoreFormDetailRepository.findByProofFilename("stored.png")).thenReturn(List.of(detail));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.getProofBytes(999L, "stored.png"));
    }
}
