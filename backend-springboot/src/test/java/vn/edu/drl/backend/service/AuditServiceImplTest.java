package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.drl.backend.dao.AuditLogRepository;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.model.AuditLog;
import vn.edu.drl.backend.model.ScoreForm;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.impl.AuditServiceImpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditServiceImplTest {

    @Mock
    private AuditLogRepository auditLogRepository;
    @Mock
    private ScoreFormRepository scoreFormRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private AuditServiceImpl auditService;

    @Test
    void log_SavesAuditLogWithReferences() {
        ScoreForm form = new ScoreForm();
        form.setId(10L);
        User user = new User();
        user.setId(20L);

        when(scoreFormRepository.getReferenceById(10L)).thenReturn(form);
        when(userRepository.getReferenceById(20L)).thenReturn(user);

        auditService.log(10L, 20L, "SUBMIT", "DRAFT", "SUBMITTED", "Submitted form");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();
        assertEquals(form, saved.getScoreForm());
        assertEquals(user, saved.getUser());
        assertEquals("SUBMIT", saved.getAction());
        assertEquals("DRAFT", saved.getFromStatus());
        assertEquals("SUBMITTED", saved.getToStatus());
        assertEquals("Submitted form", saved.getNote());
    }
}
