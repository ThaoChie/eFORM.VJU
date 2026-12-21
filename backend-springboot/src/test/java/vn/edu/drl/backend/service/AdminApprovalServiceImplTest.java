package vn.edu.drl.backend.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.drl.backend.dao.FieldMasterRepository;
import vn.edu.drl.backend.dao.FormVersionRepository;
import vn.edu.drl.backend.dao.ProfileCorrectionRequestRepository;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.request.RejectRequest;
import vn.edu.drl.backend.dto.response.AdminApprovalItemResponse;
import vn.edu.drl.backend.enu.FormVersionStatus;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.FieldMaster;
import vn.edu.drl.backend.model.FormVersion;
import vn.edu.drl.backend.model.ScoreForm;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.impl.AdminApprovalServiceImpl;
import vn.edu.drl.backend.service.interfaces.FormVersionService;
import vn.edu.drl.backend.service.interfaces.NotificationService;
import vn.edu.drl.backend.service.interfaces.WorkflowService;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminApprovalServiceImplTest {

    @Mock
    private FormVersionRepository formVersionRepository;
    @Mock
    private FieldMasterRepository fieldMasterRepository;
    @Mock
    private ScoreFormRepository scoreFormRepository;
    @Mock
    private FormVersionService formVersionService;
    @Mock
    private WorkflowService workflowService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ProfileCorrectionRequestRepository profileCorrectionRepository;
    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private AdminApprovalServiceImpl service;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(1L, null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getPendingQueue_PendingAndAll() {
        User creator = new User();
        creator.setId(1L);
        creator.setFullName("Admin");

        FormVersion fv = new FormVersion();
        fv.setId(10L);
        fv.setFormCode("DRL");
        fv.setVersionNo("1");
        fv.setFormName("Form 1");
        fv.setStatus(FormVersionStatus.DRAFT);
        fv.setCreatedBy(creator);
        fv.setCreatedAt(Instant.now());

        FieldMaster fm = new FieldMaster();
        fm.setId(20L);
        fm.setFieldCode("f_code");
        fm.setFieldName("Field");
        fm.setIsActive(false);
        fm.setCreatedAt(Instant.now());

        User student = new User();
        student.setId(2L);
        student.setFullName("SV A");
        student.setUserCode("SV01");
        ScoreForm sf = new ScoreForm();
        sf.setId(30L);
        sf.setStudent(student);
        sf.setStatus(ScoreFormStatus.SUBMITTED);
        sf.setCreatedAt(Instant.now());

        when(formVersionRepository.findByStatus(FormVersionStatus.DRAFT)).thenReturn(List.of(fv));
        when(fieldMasterRepository.findByIsActive(false)).thenReturn(List.of(fm));
        when(scoreFormRepository.findByStatusIn(any())).thenReturn(List.of(sf));

        List<AdminApprovalItemResponse> pending = service.getPendingQueue("PENDING");
        assertEquals(3, pending.size());

        when(formVersionRepository.findAll()).thenReturn(List.of(fv));
        when(fieldMasterRepository.findAll()).thenReturn(List.of(fm));
        when(scoreFormRepository.findAll()).thenReturn(List.of(sf));

        List<AdminApprovalItemResponse> all = service.getPendingQueue("ALL");
        assertEquals(3, all.size());
    }

    @Test
    void approveAndReject_AllTypes() {
        FormVersion fv = new FormVersion();
        fv.setId(10L);
        when(formVersionRepository.findById(10L)).thenReturn(Optional.of(fv));
        service.approve("FORM_VERSION", 10L, "ok");
        verify(formVersionService).activateTemplate(10L, "ok");
        service.reject("FORM_VERSION", 10L, "no");
        verify(formVersionService).deactivateTemplate(10L, "no");

        FieldMaster fm = new FieldMaster();
        fm.setId(20L);
        when(fieldMasterRepository.findById(20L)).thenReturn(Optional.of(fm));
        service.approve("FIELD_CODE", 20L, "ok");
        assertTrue(fm.getIsActive());
        service.reject("FIELD_CODE", 20L, "no");
        assertFalse(fm.getIsActive());

        ScoreForm sf = new ScoreForm();
        sf.setId(30L);
        sf.setStatus(ScoreFormStatus.SUBMITTED);
        sf.setIsLocked(false);
        when(scoreFormRepository.findById(30L)).thenReturn(Optional.of(sf));
        service.approve("SCORE_FORM", 30L, "ok");
        assertEquals(ScoreFormStatus.DEAN_APPROVED, sf.getStatus());

        service.reject("SCORE_FORM", 30L, "bad");
        verify(workflowService).rejectForm(eq(1L), eq(30L), any(RejectRequest.class));

        assertThrows(RuntimeException.class, () -> service.approve("UNKNOWN", 1L, "x"));
        assertThrows(RuntimeException.class, () -> service.reject("UNKNOWN", 1L, "x"));
    }
}
