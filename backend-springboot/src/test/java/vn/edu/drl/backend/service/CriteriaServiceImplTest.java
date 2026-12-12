package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.drl.backend.dao.CriteriaRepository;
import vn.edu.drl.backend.dao.FieldMasterRepository;
import vn.edu.drl.backend.dao.SemesterRepository;
import vn.edu.drl.backend.dto.request.CriteriaRequest;
import vn.edu.drl.backend.dto.response.CriteriaResponse;
import vn.edu.drl.backend.model.Criteria;
import vn.edu.drl.backend.model.FieldMaster;
import vn.edu.drl.backend.model.Semester;
import vn.edu.drl.backend.service.impl.CriteriaServiceImpl;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CriteriaServiceImplTest {

    @Mock
    private CriteriaRepository criteriaRepository;
    @Mock
    private SemesterRepository semesterRepository;
    @Mock
    private FieldMasterRepository fieldMasterRepository;

    @InjectMocks
    private CriteriaServiceImpl service;

    private Criteria buildCriteria(Long id, Long semId, Long fieldId) {
        Semester s = new Semester();
        s.setId(semId);
        FieldMaster fm = new FieldMaster();
        fm.setId(fieldId);
        fm.setIsActive(true);
        Criteria c = new Criteria();
        c.setId(id);
        c.setSemester(s);
        c.setFieldMaster(fm);
        c.setCriteriaCode("C1");
        c.setTitle("Title");
        c.setCategory("Cat");
        c.setMaxScore(BigDecimal.TEN);
        c.setRequiresProof(false);
        c.setOrderIndex(1);
        return c;
    }

    @Test
    void getAndDeleteCriteria() {
        Criteria c = buildCriteria(1L, 10L, 20L);
        when(criteriaRepository.findBySemesterId(10L)).thenReturn(List.of(c));
        assertEquals(1, service.getCriteriaBySemester(10L).size());

        when(criteriaRepository.findById(1L)).thenReturn(Optional.of(c));
        assertEquals("C1", service.getCriteriaById(1L).getCriteriaCode());

        when(criteriaRepository.findById(2L)).thenReturn(Optional.empty());
        assertThrows(RuntimeException.class, () -> service.getCriteriaById(2L));

        service.deleteCriteria(1L);
        verify(criteriaRepository).deleteById(1L);
    }

    @Test
    void createAndUpdateCriteria() {
        Semester sem1 = new Semester();
        sem1.setId(10L);
        Semester sem2 = new Semester();
        sem2.setId(11L);
        FieldMaster fm1 = new FieldMaster();
        fm1.setId(20L);
        fm1.setIsActive(true);
        FieldMaster fm2 = new FieldMaster();
        fm2.setId(21L);
        fm2.setIsActive(false);

        CriteriaRequest req = new CriteriaRequest();
        req.setSemesterId(10L);
        req.setFieldId(20L);
        req.setCriteriaCode("C1");
        req.setTitle("Title");
        req.setCategory("Cat");
        req.setMaxScore(BigDecimal.TEN);
        req.setRequiresProof(true);
        req.setOrderIndex(1);

        when(semesterRepository.findById(10L)).thenReturn(Optional.of(sem1));
        when(fieldMasterRepository.findById(20L)).thenReturn(Optional.of(fm1));
        when(criteriaRepository.save(any(Criteria.class))).thenAnswer(inv -> {
            Criteria saved = inv.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        CriteriaResponse created = service.createCriteria(req);
        assertEquals("C1", created.getCriteriaCode());

        // Inactive FieldMaster throws
        req.setFieldId(21L);
        when(fieldMasterRepository.findById(21L)).thenReturn(Optional.of(fm2));
        assertThrows(RuntimeException.class, () -> service.createCriteria(req));

        // Update changing semester and field
        Criteria existing = buildCriteria(1L, 10L, 20L);
        when(criteriaRepository.findById(1L)).thenReturn(Optional.of(existing));
        when(semesterRepository.findById(11L)).thenReturn(Optional.of(sem2));
        fm2.setIsActive(true);

        req.setSemesterId(11L);
        req.setFieldId(21L);
        CriteriaResponse updated = service.updateCriteria(1L, req);
        assertEquals(11L, updated.getSemesterId());
        assertEquals(21L, updated.getFieldId());
    }
}
