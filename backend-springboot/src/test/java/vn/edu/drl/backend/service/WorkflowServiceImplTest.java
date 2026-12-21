package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.request.ClassApproveRequest;
import vn.edu.drl.backend.dto.request.DeanApproveBatchRequest;
import vn.edu.drl.backend.dto.request.RejectRequest;
import vn.edu.drl.backend.dto.response.DeanApproveBatchResponse;
import vn.edu.drl.backend.dto.response.WorkflowDetailResponse;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.exception.BusinessException;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.engine.*;
import vn.edu.drl.backend.service.impl.WorkflowServiceImpl;
import vn.edu.drl.backend.service.interfaces.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkflowServiceImplTest {

    @Mock private ScoreFormRepository scoreFormRepository;
    @Mock private ScoreFormDetailRepository scoreFormDetailRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuditService auditService;
    @Mock private NotificationService notificationService;
    @Mock private SignatureLogRepository signatureLogRepository;
    @Mock private PythonRenderClient renderClient;
    @Mock private PdfSignatureEngine signatureEngine;
    @Mock private PdfLockEngine lockEngine;
    @Mock private PdfHashEngine hashEngine;
    @Mock private StorageService storageService;
    @Mock private WorkflowBatchHelperService batchHelperService;
    @Mock private ClassRepository classRepository;
    @Mock private EmailService emailService;

    @InjectMocks
    private WorkflowServiceImpl service;

    private Department dept;
    private ClassEntity cls;
    private User student;
    private User leader;
    private User dean;
    private ScoreForm form;
    private ScoreFormDetail detail;

    @BeforeEach
    void setUp() {
        dept = new Department();
        dept.setId(1L);
        dept.setDeptName("CNTT");

        cls = new ClassEntity();
        cls.setId(2L);
        cls.setClassCode("IT1");
        cls.setClassName("IT 1");
        cls.setDepartment(dept);

        student = new User();
        student.setId(10L);
        student.setUserCode("SV01");
        student.setFullName("Sinh Vien");
        student.setRole(Role.STUDENT);
        student.setClassEntity(cls);
        student.setDepartment(dept);

        leader = new User();
        leader.setId(20L);
        leader.setFullName("Leader");
        leader.setRole(Role.CLASS_LEADER);
        leader.setClassEntity(cls);

        dean = new User();
        dean.setId(30L);
        dean.setFullName("Dean");
        dean.setRole(Role.DEAN);
        dean.setDepartment(dept);

        form = new ScoreForm();
        form.setId(100L);
        form.setStudent(student);
        form.setStatus(ScoreFormStatus.SUBMITTED);
        form.setIsLocked(false);
        form.setStudentTotal(new BigDecimal("80"));

        Criteria crit = new Criteria();
        crit.setId(5L);
        crit.setCriteriaCode("C1");
        crit.setTitle("Crit 1");
        crit.setMaxScore(new BigDecimal("100"));
        crit.setOrderIndex(1);

        detail = new ScoreFormDetail();
        detail.setId(50L);
        detail.setScoreForm(form);
        detail.setCriteria(crit);
        detail.setStudentScore(new BigDecimal("80"));
    }

    @Test
    void getPendingQueue_AllRoles() {
        var pageable = PageRequest.of(0, 10);
        when(userRepository.findById(20L)).thenReturn(Optional.of(leader));
        when(scoreFormRepository.findPendingQueueForClassReviewer(ScoreFormStatus.SUBMITTED, 2L, 20L, pageable))
                .thenReturn(new PageImpl<>(List.of(form)));
        assertEquals(1, service.getPendingQueue(20L, pageable).getTotalElements());

        when(userRepository.findById(30L)).thenReturn(Optional.of(dean));
        when(scoreFormRepository.findByStatusAndStudentDepartmentId(ScoreFormStatus.CLASS_APPROVED, 1L, pageable))
                .thenReturn(new PageImpl<>(List.of(form)));
        assertEquals(1, service.getPendingQueue(30L, pageable).getTotalElements());

        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        assertThrows(RuntimeException.class, () -> service.getPendingQueue(10L, pageable));

        User admin = new User();
        admin.setId(40L);
        admin.setRole(Role.ADMIN);
        when(userRepository.findById(40L)).thenReturn(Optional.of(admin));
        when(scoreFormRepository.findAll(pageable)).thenReturn(new PageImpl<>(List.of(form)));
        assertEquals(1, service.getPendingQueue(40L, pageable).getTotalElements());
    }

    @Test
    void getFormDetail_ReturnsDetailsAndSignatures() {
        when(userRepository.findById(20L)).thenReturn(Optional.of(leader));
        when(scoreFormRepository.findById(100L)).thenReturn(Optional.of(form));
        when(signatureLogRepository.findByScoreFormId(100L)).thenReturn(List.of());
        when(scoreFormDetailRepository.findByScoreFormIdWithCriteria(100L)).thenReturn(List.of(detail));

        WorkflowDetailResponse res = service.getFormDetail(20L, 100L);
        assertEquals(100L, res.getScoreFormId());
        assertEquals(1, res.getDetails().size());

        // DEAN_APPROVED without real signature image must NOT synthesize a mock signature
        form.setStatus(ScoreFormStatus.DEAN_APPROVED);
        when(userRepository.findById(30L)).thenReturn(Optional.of(dean));
        SignatureLog s1 = new SignatureLog(); s1.setSignOrder(1); s1.setSignatureImgUrl("data:image/png;base64,AAA"); s1.setIsRevoked(false);
        SignatureLog s2 = new SignatureLog(); s2.setSignOrder(2); s2.setSignatureImgUrl("data:image/png;base64,BBB"); s2.setSigner(leader); s2.setIsRevoked(false);
        SignatureLog s3 = new SignatureLog(); s3.setSignOrder(3); s3.setSignerRole(Role.DEAN); s3.setSigner(dean); s3.setIsRevoked(false);
        when(signatureLogRepository.findByScoreFormId(100L)).thenReturn(List.of(s1, s2, s3));
        when(userRepository.findByDepartmentIdAndRole(1L, Role.DEAN)).thenReturn(List.of(dean));
        WorkflowDetailResponse deanResNoSig = service.getFormDetail(30L, 100L);
        assertNull(deanResNoSig.getDeanSignature());

        // When Dean has a real signature in SignatureLog, it is returned
        s3.setSignatureImgUrl("data:image/png;base64,CCC");
        WorkflowDetailResponse deanRes = service.getFormDetail(30L, 100L);
        assertNotNull(deanRes.getDeanSignature());
    }

    @Test
    void classApprove_SuccessAndSelfReviewBlocked() {
        ClassApproveRequest req = new ClassApproveRequest();
        ClassApproveRequest.DraftDetail dd = new ClassApproveRequest.DraftDetail();
        dd.setCriteriaId(5L);
        dd.setClassScore(new BigDecimal("85"));
        req.setDetails(List.of(dd));
        req.setNote("Nhận xét đánh giá đạt chuẩn 10 ký tự");

        when(userRepository.findById(20L)).thenReturn(Optional.of(leader));
        when(scoreFormRepository.findById(100L)).thenReturn(Optional.of(form));
        when(scoreFormDetailRepository.findByScoreFormId(100L)).thenReturn(List.of(detail));
        when(userRepository.findByDepartmentIdAndRole(1L, Role.DEAN)).thenReturn(List.of(dean));

        assertThrows(BusinessException.class, () -> service.classApprove(20L, 100L, req, "127.0.0.1"));
        leader.setSignatureSpecimenUrl("data:image/png;base64,BBB");

        service.classApprove(20L, 100L, req, "127.0.0.1");
        assertEquals(ScoreFormStatus.CLASS_APPROVED, form.getStatus());
        assertEquals(new BigDecimal("85"), form.getClassTotal());
        verify(auditService).log(eq(100L), eq(20L), eq("CLASS_APPROVE"), eq("SUBMITTED"), eq("CLASS_APPROVED"), eq("Nhận xét đánh giá đạt chuẩn 10 ký tự"));

        // Save review draft keeps SUBMITTED
        form.setStatus(ScoreFormStatus.SUBMITTED);
        service.saveClassReviewDraft(20L, 100L, req);
        assertEquals(ScoreFormStatus.SUBMITTED, form.getStatus());

        // Self review blocked
        form.setStatus(ScoreFormStatus.SUBMITTED);
        form.setStudent(leader);
        assertThrows(BusinessException.class, () -> service.classApprove(20L, 100L, req, "127.0.0.1"));

        // BUS-CLS02-02: Head Class Leader cannot approve another Head Class Leader's form; Deputy can
        User otherLeader = new User();
        otherLeader.setId(21L);
        otherLeader.setRole(Role.CLASS_LEADER);
        otherLeader.setPositionTitle("Lớp trưởng");
        otherLeader.setClassEntity(cls);
        form.setStudent(otherLeader);
        leader.setPositionTitle("Lớp trưởng");
        assertThrows(BusinessException.class, () -> service.classApprove(20L, 100L, req, "127.0.0.1"));

        leader.setPositionTitle("Lớp phó");
        service.classApprove(20L, 100L, req, "127.0.0.1");
        assertEquals(ScoreFormStatus.CLASS_APPROVED, form.getStatus());

        // Cross-class access blocked (403 FORBIDDEN_SCOPE)
        ClassEntity otherClass = new ClassEntity();
        otherClass.setId(999L);
        otherLeader.setClassEntity(otherClass);
        form.setStatus(ScoreFormStatus.SUBMITTED);
        assertThrows(AccessDeniedException.class, () -> service.getFormDetail(20L, 100L));
    }

    @Test
    void rejectForm_SuccessAndRevokesSignatures() {
        form.setStatus(ScoreFormStatus.CLASS_APPROVED);
        SignatureLog sl = new SignatureLog();
        sl.setIsRevoked(false);

        RejectRequest req = new RejectRequest();
        req.setReason("Thiếu minh chứng");

        when(userRepository.findById(30L)).thenReturn(Optional.of(dean));
        when(scoreFormRepository.findById(100L)).thenReturn(Optional.of(form));
        when(signatureLogRepository.findByScoreFormId(100L)).thenReturn(List.of(sl));
        when(userRepository.findByClassEntityIdAndRole(2L, Role.CLASS_LEADER)).thenReturn(List.of(leader));

        service.rejectForm(30L, 100L, req);
        assertEquals(ScoreFormStatus.REJECTED, form.getStatus());
        assertTrue(sl.getIsRevoked());
        verify(emailService).sendFormRejectedEmail(form, "Ban Chủ nhiệm Khoa", "Thiếu minh chứng");

        // Blank reject reason must fail ERR-027
        form.setStatus(ScoreFormStatus.SUBMITTED);
        RejectRequest emptyReq = new RejectRequest();
        assertThrows(BusinessException.class, () -> service.rejectForm(30L, 100L, emptyReq));
    }

    @Test
    void deanApproveBatch_Batches_BatchForms_And_Reminders() {
        when(userRepository.findById(30L)).thenReturn(Optional.of(dean));
        doNothing().when(batchHelperService).processSingleForm(eq(30L), eq(100L), any(), anyString());
        doThrow(new RuntimeException("Err")).when(batchHelperService).processSingleForm(eq(30L), eq(101L), any(), anyString());

        DeanApproveBatchRequest req = new DeanApproveBatchRequest();
        req.setIds(List.of(100L, 101L));
        req.setSignatureBase64("sig");

        DeanApproveBatchResponse res = service.deanApproveBatch(30L, req, "127.0.0.1");
        assertEquals(2, res.getTotal());
        assertEquals(1, res.getSuccess());
        assertEquals(1, res.getFailed());

        assertThrows(AccessDeniedException.class, () -> service.deanApproveBatch(null, req, "127.0.0.1"));

        when(classRepository.findByDepartmentId(1L)).thenReturn(List.of(cls));
        when(userRepository.countStudentsByClassGrouped(anyList())).thenReturn(List.<Object[]>of(new Object[]{2L, 30L}));
        when(scoreFormRepository.countFormsByClassAndStatusGrouped())
                .thenReturn(List.<Object[]>of(new Object[]{2L, ScoreFormStatus.CLASS_APPROVED, 3L}));
        when(userRepository.findByRole(Role.CLASS_LEADER)).thenReturn(List.of(leader));
        assertEquals(1, service.getDeanBatches(30L).size());

        form.setStatus(ScoreFormStatus.CLASS_APPROVED);
        when(scoreFormRepository.findByStudentDepartmentIdWithStudentAndClass(1L)).thenReturn(List.of(form));
        assertEquals(1, service.getBatchForms(30L, "all", "PENDING").size());

        when(classRepository.findById(2L)).thenReturn(Optional.of(cls));
        when(scoreFormRepository.findByStudentClassEntityIdWithStudentAndClass(2L)).thenReturn(List.of(form));
        assertEquals(1, service.getBatchForms(30L, "2", "ALL").size());

        when(classRepository.findByClassCode("IT1")).thenReturn(Optional.of(cls));
        assertEquals(0, service.getBatchForms(30L, "IT1", "DONE").size());

        when(classRepository.findAll()).thenReturn(List.of(cls));
        when(scoreFormRepository.findByStudentClassEntityIdAndStatus(2L, ScoreFormStatus.SUBMITTED))
                .thenReturn(List.of(form));
        when(userRepository.findByClassEntityIdAndRole(2L, Role.CLASS_LEADER)).thenReturn(List.of(leader));
        assertEquals(1, service.triggerClassLeaderReminders().get("sentCount"));
    }
}
