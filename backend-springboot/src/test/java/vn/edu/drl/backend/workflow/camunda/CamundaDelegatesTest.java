package vn.edu.drl.backend.workflow.camunda;

import org.camunda.bpm.engine.delegate.DelegateExecution;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.interfaces.EmailService;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CamundaDelegatesTest {

    @Mock private UserRepository userRepository;
    @Mock private EmailService emailService;
    @Mock private DelegateExecution execution;

    @Test
    void expireSignaturePermissionDelegate_AllBranches() {
        ExpireSignaturePermissionDelegate delegate = new ExpireSignaturePermissionDelegate(userRepository);

        when(execution.getVariable("userId")).thenReturn(null);
        delegate.execute(execution);
        verifyNoInteractions(userRepository);

        when(execution.getVariable("userId")).thenReturn(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());
        delegate.execute(execution);
        verify(userRepository, never()).save(any());

        User user = new User();
        user.setId(10L);
        user.setIsSignatureLocked(false);
        user.setSignatureUnlockedUntil(Instant.now());
        when(execution.getVariable("userId")).thenReturn(10L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        delegate.execute(execution);

        assertTrue(user.getIsSignatureLocked());
        assertNull(user.getSignatureUnlockedUntil());
        verify(userRepository).save(user);
    }

    @Test
    void sendSignaturePermissionDelegate_AllBranches() {
        SendSignaturePermissionDelegate delegate = new SendSignaturePermissionDelegate(userRepository, emailService);

        when(execution.getVariable("userId")).thenReturn(null);
        delegate.execute(execution);
        verifyNoInteractions(emailService);

        when(execution.getVariable("userId")).thenReturn(99L);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());
        delegate.execute(execution);
        verifyNoInteractions(emailService);

        User user = new User();
        user.setId(10L);
        when(execution.getVariable("userId")).thenReturn(10L);
        when(execution.getVariable("expiryMillis")).thenReturn(System.currentTimeMillis() + 10000L);
        when(userRepository.findById(10L)).thenReturn(Optional.of(user));
        delegate.execute(execution);
        verify(emailService).sendSignaturePermissionEmail(eq(user), any(Instant.class));

        doThrow(new RuntimeException("SMTP fail")).when(emailService).sendSignaturePermissionEmail(any(), any());
        assertDoesNotThrow(() -> delegate.execute(execution));
    }
}
