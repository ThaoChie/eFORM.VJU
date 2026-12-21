package vn.edu.drl.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.drl.backend.dao.CriteriaRepository;
import vn.edu.drl.backend.dao.FieldMasterRepository;
import vn.edu.drl.backend.dao.FormVersionRepository;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dao.SemesterRepository;
import vn.edu.drl.backend.dto.request.FormTemplateRequest;
import vn.edu.drl.backend.dto.response.FormVersionResponse;
import vn.edu.drl.backend.enu.FormVersionStatus;
import vn.edu.drl.backend.model.Criteria;
import vn.edu.drl.backend.model.FieldMaster;
import vn.edu.drl.backend.model.FormVersion;
import vn.edu.drl.backend.model.Semester;
import vn.edu.drl.backend.service.impl.FormVersionServiceImpl;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FormVersionServiceImplTest {

    @Mock
    private FormVersionRepository formVersionRepository;
    @Mock
    private SemesterRepository semesterRepository;
    @Mock
    private FieldMasterRepository fieldMasterRepository;
    @Mock
    private CriteriaRepository criteriaRepository;
    @Mock
    private ScoreFormRepository scoreFormRepository;

    private FormVersionServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new FormVersionServiceImpl(
                formVersionRepository, semesterRepository, fieldMasterRepository,
                criteriaRepository, scoreFormRepository, new ObjectMapper());
    }

    @Test
    void getAndCheckDeactivate() {
        Semester s = new Semester();
        s.setId(1L);
        s.setSemesterName("HK1");
        FormVersion fv = new FormVersion();
        fv.setId(10L);
        fv.setFormCode("DRL");
        fv.setFormName("Form");
        fv.setVersionNo("v1.0");
        fv.setSemester(s);
        fv.setStatus(FormVersionStatus.ACTIVE);

        when(formVersionRepository.findAll()).thenReturn(List.of(fv));
        assertEquals(1, service.getTemplates().size());

        when(formVersionRepository.findById(10L)).thenReturn(Optional.of(fv));
        when(formVersionRepository.findByFormCodeOrderByCreatedAtDesc("DRL")).thenReturn(List.of(fv));
        assertEquals(1, service.getTemplateVersions(10L).size());
        assertEquals("DRL", service.getTemplateById(10L).getFormCode());

        when(scoreFormRepository.countUnfinishedByFormVersionId(10L)).thenReturn(2L);
        Map<String, Object> check = service.checkDeactivate(10L);
        assertEquals(false, check.get("canDeactivate"));
    }

    @Test
    void createAndUpdateAndActivateAndDeactivate() {
        Semester s = new Semester();
        s.setId(1L);
        s.setSemesterName("HK1");

        FormVersion old = new FormVersion();
        old.setId(5L);
        old.setVersionNo("v1.0");
        old.setStatus(FormVersionStatus.ACTIVE);

        FieldMaster fm = new FieldMaster();
        fm.setFieldCode("f1");
        fm.setIsActive(true);

        FormTemplateRequest req = new FormTemplateRequest();
        req.setFormCode("DRL");
        req.setFormName("Form 2026");
        req.setSemesterId(1L);
        req.setStatus(FormVersionStatus.ACTIVE);
        req.setTemplateLayoutJson("{\"fields\":[{\"fieldCode\":\"f1\"},{\"fieldCode\":\"sign_student\"}]}");

        Criteria c100 = new Criteria();
        c100.setMaxScore(new BigDecimal("100"));
        when(criteriaRepository.findBySemesterId(1L)).thenReturn(List.of(c100));
        when(fieldMasterRepository.findByFieldCode("f1")).thenReturn(Optional.of(fm));
        when(semesterRepository.findById(1L)).thenReturn(Optional.of(s));
        when(formVersionRepository.findByFormCodeOrderByCreatedAtDesc("DRL")).thenReturn(List.of(old));
        when(formVersionRepository.findByFormCodeAndSemesterIdAndStatus("DRL", 1L, FormVersionStatus.ACTIVE))
                .thenReturn(Optional.of(old));
        when(scoreFormRepository.countUnfinishedByFormVersionId(5L)).thenReturn(0L);
        when(formVersionRepository.save(any(FormVersion.class))).thenAnswer(inv -> inv.getArgument(0));

        FormVersionResponse created = service.createTemplate(req);
        assertEquals("v1.1", created.getVersionNo());
        assertEquals(FormVersionStatus.INACTIVE, old.getStatus());

        // Update
        FormVersion existing = new FormVersion();
        existing.setId(10L);
        existing.setSemester(s);
        existing.setStatus(FormVersionStatus.DRAFT);
        existing.setFormCode("DRL");
        when(formVersionRepository.findById(10L)).thenReturn(Optional.of(existing));
        FormVersionResponse updated = service.updateTemplate(10L, req);
        assertEquals("Form 2026", updated.getFormName());

        // Activate fails if criteria != 100
        Criteria c = new Criteria();
        c.setMaxScore(new BigDecimal("50"));
        when(criteriaRepository.findBySemesterId(1L)).thenReturn(List.of(c));
        assertThrows(RuntimeException.class, () -> service.activateTemplate(10L));

        c.setMaxScore(new BigDecimal("100"));
        FormVersionResponse activated = service.activateTemplate(10L);
        assertEquals(FormVersionStatus.ACTIVE, activated.getStatus());

        // Deactivate fails if pending > 0
        when(scoreFormRepository.countUnfinishedByFormVersionId(10L)).thenReturn(1L);
        assertThrows(RuntimeException.class, () -> service.deactivateTemplate(10L, "reason"));

        when(scoreFormRepository.countUnfinishedByFormVersionId(10L)).thenReturn(0L);
        FormVersionResponse deactivated = service.deactivateTemplate(10L, "reason");
        assertEquals(FormVersionStatus.INACTIVE, deactivated.getStatus());

        // BUS-ADM07-01: Editing ACTIVE version clones a new DRAFT version
        existing.setStatus(FormVersionStatus.ACTIVE);
        existing.setVersionNo("1.0");
        FormVersionResponse cloned = service.updateTemplate(10L, req);
        assertEquals(FormVersionStatus.DRAFT, cloned.getStatus());
        assertEquals("1.1", cloned.getVersionNo());
    }
}
