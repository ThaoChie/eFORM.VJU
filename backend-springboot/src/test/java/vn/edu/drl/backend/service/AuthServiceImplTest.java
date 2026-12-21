package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import vn.edu.drl.backend.dao.PasswordResetTokenRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.request.ChangePasswordRequest;
import vn.edu.drl.backend.dto.request.LoginRequest;
import vn.edu.drl.backend.dto.request.NotificationPreferencesRequest;
import vn.edu.drl.backend.dto.request.ResetPasswordRequest;
import vn.edu.drl.backend.dto.response.AuthResponse;
import vn.edu.drl.backend.dto.response.AuthUserResponse;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.exception.BusinessException;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.security.JwtUtil;
import vn.edu.drl.backend.service.impl.AuthServiceImpl;
import vn.edu.drl.backend.service.interfaces.EmailService;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtil jwtUtil;
    @Mock private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock private EmailService emailService;

    @InjectMocks
    private AuthServiceImpl service;

    private User activeUser;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, "configuredDefaultPassword", "TempInit123");
        activeUser = new User();
        activeUser.setId(1L);
        activeUser.setEmail("sv@vju.ac.vn");
        activeUser.setFullName("Sinh Vien");
        activeUser.setPasswordHash("hashed");
        activeUser.setRole(Role.STUDENT);
        activeUser.setStatus(1);
        activeUser.setIsActive(true);
        activeUser.setIsFirstLogin(false);
        activeUser.setMustChangePassword(false);
    }

    @Test
    void login_SuccessAndFailureCases() {
        LoginRequest req = new LoginRequest();
        req.setEmail("sv@vju.ac.vn");
        req.setPassword("Pass1234");

        when(userRepository.findByEmailIgnoreCase("sv@vju.ac.vn")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("Pass1234", "hashed")).thenReturn(true);
        when(jwtUtil.generateToken(1L, "STUDENT", null, null)).thenReturn("jwt-token");

        AuthResponse res = service.login(req);
        assertEquals("jwt-token", res.getToken());
        assertFalse(res.getIsFirstLogin());

        when(passwordEncoder.matches("Pass1234", "hashed")).thenReturn(false);
        assertThrows(RuntimeException.class, () -> service.login(req));

        activeUser.setStatus(0);
        assertThrows(RuntimeException.class, () -> service.login(req));
    }

    @Test
    void changePassword_SuccessAndValidation() {
        ChangePasswordRequest req = new ChangePasswordRequest();
        req.setOldPassword("OldPass1");
        req.setNewPassword("NewPass1");

        when(userRepository.findById(1L)).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("OldPass1", "hashed")).thenReturn(true);
        when(passwordEncoder.encode("NewPass1")).thenReturn("new-hash");

        service.changePassword(1L, req);
        assertEquals("new-hash", activeUser.getPasswordHash());
        verify(userRepository).saveAndFlush(activeUser);

        assertThrows(SecurityException.class, () -> service.changePassword(null, req));
        req.setNewPassword("weak");
        assertThrows(IllegalArgumentException.class, () -> service.changePassword(1L, req));
    }

    @Test
    void me_ReturnsUserInfoWithClassAndDept() {
        Department d = new Department();
        d.setDeptName("CNTT");
        Major m = new Major();
        m.setMajorName("BCSE");
        ClassEntity cls = new ClassEntity();
        cls.setClassName("IT1");
        cls.setClassCode("IT1");
        cls.setAcademicCohort("K2026");
        cls.setDepartment(d);
        cls.setMajor(m);
        activeUser.setClassEntity(cls);

        when(userRepository.findById(1L)).thenReturn(Optional.of(activeUser));
        AuthUserResponse me = service.me(1L);
        assertEquals("IT1", me.getClassName());
        assertEquals("CNTT", me.getDepartmentName());
        assertEquals("SV2026001", me.getUserCode());
    }

    @Test
    void forgotVerifyAndResetPassword() {
        when(userRepository.findByEmailIgnoreCase("sv@vju.ac.vn")).thenReturn(Optional.of(activeUser));
        service.forgotPassword("sv@vju.ac.vn");
        verify(passwordResetTokenRepository).save(any(PasswordResetToken.class));
        verify(emailService).sendPasswordResetEmail(eq(activeUser), anyString(), anyString());

        PasswordResetToken tok = PasswordResetToken.builder()
                .user(activeUser)
                .token("tok123")
                .otp("654321")
                .expiresAt(Instant.now().plus(10, ChronoUnit.MINUTES))
                .isUsed(false)
                .build();
        when(passwordResetTokenRepository.findByUserIdAndOtpAndIsUsedFalse(1L, "654321")).thenReturn(Optional.of(tok));
        service.verifyResetOtp("sv@vju.ac.vn", "654321");

        ResetPasswordRequest resetReq = new ResetPasswordRequest();
        resetReq.setToken("tok123");
        resetReq.setNewPassword("StrongPass1");
        when(passwordResetTokenRepository.findByTokenAndIsUsedFalse("tok123")).thenReturn(Optional.of(tok));
        when(passwordEncoder.encode("StrongPass1")).thenReturn("reset-hash");

        service.resetPassword(resetReq);
        assertTrue(tok.getIsUsed());
        assertEquals("reset-hash", activeUser.getPasswordHash());

        assertThrows(BusinessException.class, () -> service.resetPassword(null));

        NotificationPreferencesRequest prefReq = new NotificationPreferencesRequest();
        prefReq.setEmailRemindersEnabled(false);
        prefReq.setEmailClassUpdatesEnabled(true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(activeUser));
        service.updateNotificationPreferences(1L, prefReq);
        assertFalse(activeUser.getEmailRemindersEnabled());
    }

    @Test
    void reportProfileError_andCompleteProfile_success() {
        vn.edu.drl.backend.dao.ProfileErrorTicketRepository ticketRepo = mock(vn.edu.drl.backend.dao.ProfileErrorTicketRepository.class);
        vn.edu.drl.backend.service.interfaces.NotificationService notifSvc = mock(vn.edu.drl.backend.service.interfaces.NotificationService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "profileErrorTicketRepository", ticketRepo);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "notificationService", notifSvc);

        when(userRepository.findById(1L)).thenReturn(Optional.of(activeUser));
        when(userRepository.findByRole(Role.ADMIN)).thenReturn(java.util.List.of());

        assertThrows(BusinessException.class, () -> service.reportProfileError(1L, "", "desc", null));
        service.reportProfileError(1L, "Họ và tên", "Sai chính tả", null);
        verify(ticketRepo).save(any());
        verify(notifSvc).createBatchNotifications(any(), any(), any(), any(), any());

        activeUser.setFullName("");
        activeUser.setDob(null);
        service.completeProfile(1L, "Nguyễn Văn B", "2004-05-10");
        assertEquals("Nguyễn Văn B", activeUser.getFullName());
        assertEquals(java.time.LocalDate.of(2004, 5, 10), activeUser.getDob());
    }
}
