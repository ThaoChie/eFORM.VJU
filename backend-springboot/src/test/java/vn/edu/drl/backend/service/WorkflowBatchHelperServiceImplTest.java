package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.enu.NotificationType;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.engine.*;
import vn.edu.drl.backend.service.impl.WorkflowBatchHelperServiceImpl;
import vn.edu.drl.backend.service.interfaces.AuditService;
import vn.edu.drl.backend.service.interfaces.EmailService;
import vn.edu.drl.backend.service.interfaces.NotificationService;
import vn.edu.drl.backend.service.interfaces.StorageService;

import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkflowBatchHelperServiceImplTest {

    @Mock private ScoreFormRepository scoreFormRepository;
    @Mock private ScoreFormDetailRepository scoreFormDetailRepository;
    @Mock private UserRepository userRepository;
    @Mock private SignatureLogRepository signatureLogRepository;
    @Mock private AuditService auditService;
    @Mock private NotificationService notificationService;
    @Mock private PythonRenderClient renderClient;
    @Mock private PdfSignatureEngine signatureEngine;
    @Mock private PdfLockEngine lockEngine;
    @Mock private PdfHashEngine hashEngine;
    @Mock private StorageService storageService;
    @Mock private PadesSignatureEngine padesSignatureEngine;
    @Mock private EmailService emailService;

    @InjectMocks
    private WorkflowBatchHelperServiceImpl service;

    @Test
    void processSingleForm_ValidationGuards() {
        assertThrows(AccessDeniedException.class, () -> service.processSingleForm(null, 1L, null, "127.0.0.1"));

        User nonDean = new User();
        nonDean.setId(2L);
        nonDean.setRole(Role.STUDENT);
        when(userRepository.findById(2L)).thenReturn(Optional.of(nonDean));
        assertThrows(AccessDeniedException.class, () -> service.processSingleForm(2L, 1L, null, "127.0.0.1"));

        User dean = new User();
        dean.setId(1L);
        dean.setRole(Role.DEAN);
        when(userRepository.findById(1L)).thenReturn(Optional.of(dean));

        ScoreForm locked = new ScoreForm();
        locked.setIsLocked(true);
        when(scoreFormRepository.findById(10L)).thenReturn(Optional.of(locked));
        assertThrows(RuntimeException.class, () -> service.processSingleForm(1L, 10L, null, "127.0.0.1"));

        ScoreForm draft = new ScoreForm();
        draft.setIsLocked(false);
        draft.setStatus(ScoreFormStatus.DRAFT);
        when(scoreFormRepository.findById(11L)).thenReturn(Optional.of(draft));
        assertThrows(RuntimeException.class, () -> service.processSingleForm(1L, 11L, null, "127.0.0.1"));
    }

    @Test
    void processSingleForm_Success_SignsAndUploads() throws Exception {
        Department dept = new Department();
        dept.setId(1L);
        dept.setDeptName("CNTT");

        User dean = new User();
        dean.setId(1L);
        dean.setFullName("Dean C");
        dean.setRole(Role.DEAN);
        dean.setDepartment(dept);
        when(userRepository.findById(1L)).thenReturn(Optional.of(dean));

        ClassEntity cls = new ClassEntity();
        cls.setClassName("IT1");
        User student = new User();
        student.setId(5L);
        student.setFullName("Student A");
        student.setUserCode("SV01");
        student.setDepartment(dept);
        student.setClassEntity(cls);

        ScoreForm form = new ScoreForm();
        form.setId(100L);
        form.setIsLocked(false);
        form.setStatus(ScoreFormStatus.CLASS_APPROVED);
        form.setStudent(student);
        when(scoreFormRepository.findById(100L)).thenReturn(Optional.of(form));

        ScoreFormDetail d1 = new ScoreFormDetail();
        d1.setClassScore(new BigDecimal("85"));
        when(scoreFormDetailRepository.findByScoreFormIdWithCriteria(100L)).thenReturn(List.of(d1));

        String b64 = "data:image/png;base64," + Base64.getEncoder().encodeToString("png".getBytes());
        SignatureLog sLog1 = new SignatureLog();
        sLog1.setSignOrder(1);
        sLog1.setSignatureImgUrl(b64);
        SignatureLog sLog2 = new SignatureLog();
        sLog2.setSignOrder(2);
        sLog2.setSignatureImgUrl(b64);
        when(signatureLogRepository.findByScoreFormId(100L)).thenReturn(List.of(sLog1, sLog2));

        byte[] pdf = "%PDF-1.4".getBytes();
        when(renderClient.renderPdfStrict(anyMap())).thenReturn(pdf);
        when(signatureEngine.insertSignatureByMarker(any(), any(), anyString(), any(), anyFloat(), anyFloat())).thenReturn(pdf);
        when(padesSignatureEngine.signPdf(any(), anyString(), anyString(), anyString())).thenReturn(pdf);
        when(lockEngine.lockPdf(any())).thenReturn(pdf);
        when(hashEngine.hashPdf(pdf)).thenReturn("sha256hash");
        when(storageService.uploadBytes(pdf, "signed-pdfs", "application/pdf")).thenReturn("signed-key.pdf");

        service.processSingleForm(1L, 100L, null, "127.0.0.1");

        assertEquals(ScoreFormStatus.DEAN_APPROVED, form.getStatus());
        assertTrue(form.getIsLocked());
        assertEquals("signed-key.pdf", form.getPdfFileUrl());
        assertEquals("sha256hash", form.getPdfHashSha256());
        verify(signatureLogRepository).save(any(SignatureLog.class));
        verify(notificationService).createNotification(eq(5L), anyString(), anyString(), eq(NotificationType.SYSTEM), anyString());
        verify(emailService).sendOfficialResultEmail(form, pdf, "sha256hash");
    }
}
