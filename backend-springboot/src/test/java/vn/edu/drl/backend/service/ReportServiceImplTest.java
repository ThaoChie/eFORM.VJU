package vn.edu.drl.backend.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import vn.edu.drl.backend.dao.ScoreFormDetailRepository;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.response.WorkflowQueueItemResponse;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.impl.ReportServiceImpl;
import vn.edu.drl.backend.service.interfaces.StorageService;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

    @Mock
    private EntityManager entityManager;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ScoreFormRepository scoreFormRepository;
    @Mock
    private ScoreFormDetailRepository scoreFormDetailRepository;
    @Mock
    private StorageService storageService;

    @InjectMocks
    private ReportServiceImpl service;

    private User admin;
    private ScoreForm form;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(1L, null, List.of()));
        admin = new User();
        admin.setId(1L);
        admin.setRole(Role.ADMIN);

        Department dept = new Department();
        dept.setId(2L);
        dept.setDeptName("CNTT");
        ClassEntity cls = new ClassEntity();
        cls.setId(3L);
        cls.setClassName("IT1");

        User student = new User();
        student.setId(10L);
        student.setFullName("SV A");
        student.setUserCode("SV001");
        student.setAcademicCohort("K2026");
        student.setDepartment(dept);
        student.setClassEntity(cls);

        form = new ScoreForm();
        form.setId(100L);
        form.setStudent(student);
        form.setStatus(ScoreFormStatus.DEAN_APPROVED);
        form.setStudentTotal(new BigDecimal("85"));
        form.setClassTotal(new BigDecimal("88"));
        form.setFinalTotal(new BigDecimal("92"));
        form.setCreatedAt(Instant.now());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void mockCriteriaQueries(List<ScoreForm> forms) {
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery<ScoreForm> cq = mock(CriteriaQuery.class);
        CriteriaQuery<Long> countCq = mock(CriteriaQuery.class);
        Root<ScoreForm> root = mock(Root.class);
        Root<ScoreForm> countRoot = mock(Root.class);
        Fetch fetch = mock(Fetch.class);
        Path path = mock(Path.class);
        TypedQuery<ScoreForm> typedQuery = mock(TypedQuery.class);
        TypedQuery<Long> countTypedQuery = mock(TypedQuery.class);

        when(entityManager.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(ScoreForm.class)).thenReturn(cq);
        when(cb.createQuery(Long.class)).thenReturn(countCq);
        when(cq.from(ScoreForm.class)).thenReturn(root);
        when(countCq.from(ScoreForm.class)).thenReturn(countRoot);
        when(root.fetch(anyString(), any(JoinType.class))).thenReturn(fetch);
        when(fetch.fetch(anyString(), any(JoinType.class))).thenReturn(fetch);
        lenient().when(root.get(anyString())).thenReturn(path);
        lenient().when(countRoot.get(anyString())).thenReturn(path);
        lenient().when(path.get(anyString())).thenReturn(path);
        lenient().when(cb.equal(any(), any())).thenReturn(mock(Predicate.class));
        lenient().when(cb.like(any(), anyString())).thenReturn(mock(Predicate.class));
        lenient().when(cb.or(any(), any())).thenReturn(mock(Predicate.class));

        when(entityManager.createQuery(cq)).thenReturn(typedQuery);
        lenient().when(entityManager.createQuery(countCq)).thenReturn(countTypedQuery);
        when(typedQuery.getResultList()).thenReturn(forms);
        lenient().when(countTypedQuery.getSingleResult()).thenReturn((long) forms.size());
    }

    @Test
    void getAggregateAndExportExcel() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        mockCriteriaQueries(List.of(form));

        Page<WorkflowQueueItemResponse> page = service.getAggregate("sv", 3L, 2L, "K2026", 1L, 0, 10);
        assertEquals(1, page.getTotalElements());
        assertEquals("Xuất sắc", page.getContent().get(0).getRanking());

        ByteArrayInputStream excel = service.exportExcel("sv", 3L, 2L, "K2026", 1L);
        assertTrue(excel.available() > 0);
    }

    @Test
    void exportProofsZipAndGetSignedPdfUrl() throws Exception {
        ScoreFormDetail d1 = new ScoreFormDetail();
        d1.setId(1L);
        d1.setProofUrl("folder/proof.png");
        ScoreFormDetail d2 = new ScoreFormDetail();
        d2.setId(2L);
        d2.setProofUrl("noext");

        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(scoreFormRepository.findById(100L)).thenReturn(Optional.of(form));
        when(scoreFormDetailRepository.findByScoreFormId(100L)).thenReturn(List.of(d1, d2));
        when(storageService.getFileBytes("proofs", "folder/proof.png")).thenReturn("png".getBytes());
        when(storageService.getFileBytes("proofs", "noext")).thenThrow(new RuntimeException("missing"));

        InputStreamResource zip = service.exportProofsZip(100L);
        assertNotNull(zip);

        form.setStatus(ScoreFormStatus.DRAFT);
        assertThrows(RuntimeException.class, () -> service.getSignedPdfUrl(100L));

        form.setStatus(ScoreFormStatus.DEAN_APPROVED);
        form.setPdfFileUrl("signed.pdf");
        when(storageService.getPresignedUrl("signed-pdfs", "signed.pdf")).thenReturn("https://minio/presigned/signed.pdf");
        assertEquals("https://minio/presigned/signed.pdf", service.getSignedPdfUrl(100L));
    }
}
