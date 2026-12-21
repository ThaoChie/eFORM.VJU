package vn.edu.drl.backend.service.impl;

import vn.edu.drl.backend.service.interfaces.AuthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.request.ChangePasswordRequest;
import vn.edu.drl.backend.dto.request.LoginRequest;
import vn.edu.drl.backend.dto.response.AuthResponse;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.security.JwtUtil;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;

@Service
@Transactional
public class AuthServiceImpl implements AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final vn.edu.drl.backend.dao.PasswordResetTokenRepository passwordResetTokenRepository;
    private final vn.edu.drl.backend.service.interfaces.EmailService emailService;

    @Value("${app.security.default-password:}")
    private String configuredDefaultPassword;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private vn.edu.drl.backend.dao.ProfileErrorTicketRepository profileErrorTicketRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private vn.edu.drl.backend.service.interfaces.NotificationService notificationService;

    public AuthServiceImpl(UserRepository userRepository, 
                           PasswordEncoder passwordEncoder, 
                           JwtUtil jwtUtil,
                           vn.edu.drl.backend.dao.PasswordResetTokenRepository passwordResetTokenRepository,
                           vn.edu.drl.backend.service.interfaces.EmailService emailService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.emailService = emailService;
    }

    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new RuntimeException("UNAUTHORIZED"));
        
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new RuntimeException("UNAUTHORIZED");
        }

        boolean isUserDisabled = (user.getStatus() != null && user.getStatus() == 0)
                || Boolean.FALSE.equals(user.getIsActive());
        if (isUserDisabled) {
            throw new RuntimeException("ACCOUNT_DISABLED: Tài khoản của bạn đã bị vô hiệu hóa. Vui lòng liên hệ quản trị viên.");
        }

        Long deptId = user.getDepartment() != null ? user.getDepartment().getId() : null;
        Long classId = user.getClassEntity() != null ? user.getClassEntity().getId() : null;
        
        String token = jwtUtil.generateToken(user.getId(), user.getRole().name(), deptId, classId);
        boolean isDefaultPassword = isUsingConfiguredDefaultPassword(user.getPasswordHash());
        boolean firstLogin = Boolean.TRUE.equals(user.getIsFirstLogin()) 
                || Boolean.TRUE.equals(user.getMustChangePassword()) 
                || isDefaultPassword;
        return new AuthResponse(token, user.getRole().name(), firstLogin, firstLogin);
    }

    @Override
    public void changePassword(Long userId, ChangePasswordRequest request) {
        if (userId == null) {
            throw new SecurityException("UNAUTHORIZED");
        }

        String oldPassword = request != null ? request.getOldPassword() : null;
        String newPassword = request != null ? request.getNewPassword() : null;

        // 1. Validate dữ liệu đầu vào
        if (oldPassword == null || oldPassword.trim().isEmpty()
                || newPassword == null || newPassword.trim().isEmpty()) {
            throw new IllegalArgumentException("Mật khẩu hiện tại và mật khẩu mới không được để trống");
        }

        boolean hasUpper = newPassword.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = newPassword.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = newPassword.chars().anyMatch(Character::isDigit);
        if (newPassword.length() < 8 || !hasUpper || !hasLower || !hasDigit) {
            throw new IllegalArgumentException("ERR-010: Mật khẩu mới phải có tối thiểu 8 ký tự, gồm chữ hoa, chữ thường, số và không trùng mật khẩu cũ.");
        }

        if (newPassword.equals(oldPassword)) {
            throw new IllegalArgumentException("ERR-010: Mật khẩu mới không được trùng với mật khẩu hiện tại");
        }

        // 2. Truy vấn thông tin user theo userId trong database
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NoSuchElementException("Không tìm thấy người dùng"));

        boolean isUserDisabled = (user.getStatus() != null && user.getStatus() == 0)
                || Boolean.FALSE.equals(user.getIsActive());
        if (isUserDisabled) {
            throw new SecurityException("Tài khoản của bạn đã bị khóa hoặc vô hiệu hóa");
        }

        // 3. Kiểm tra oldPassword với mật khẩu đã băm trong DB (BCrypt compare)
        if (!passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("Mật khẩu hiện tại không chính xác");
        }

        // 4. Băm newPassword bằng BCrypt (salt rounds = 10) và cập nhật vào DB, đồng thời tắt cờ đăng nhập lần đầu
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setIsFirstLogin(false);
        user.setMustChangePassword(false);
        user.setPasswordChangedAt(java.time.Instant.now());
        userRepository.saveAndFlush(user);
        try {
            emailService.sendPasswordChangedEmail(user);
        } catch (Exception ignored) {
            // EML-02 non-blocking per BUS-NOTIF01-06
        }
    }

    public vn.edu.drl.backend.dto.response.AuthUserResponse me(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("USER_NOT_FOUND"));
        
        boolean isUserDisabled = (user.getStatus() != null && user.getStatus() == 0)
                || Boolean.FALSE.equals(user.getIsActive());
        if (isUserDisabled) {
            throw new RuntimeException("ACCOUNT_DISABLED: Tài khoản của bạn đã bị vô hiệu hóa.");
        }
        
        vn.edu.drl.backend.model.ClassEntity c = user.getClassEntity();
        String cohort = (c != null && c.getAcademicCohort() != null && !c.getAcademicCohort().trim().isEmpty()) 
                ? c.getAcademicCohort() 
                : user.getAcademicCohort();
        vn.edu.drl.backend.model.Major resolvedMajor = (c != null && c.getMajor() != null) ? c.getMajor() : user.getMajor();
        vn.edu.drl.backend.model.Department resolvedDept = (c != null && c.getDepartment() != null) ? c.getDepartment() : user.getDepartment();
        String majorName = resolvedMajor != null ? resolvedMajor.getMajorName() : null;
        String deptName = resolvedDept != null ? resolvedDept.getDeptName() : null;
        Long majorId = resolvedMajor != null ? resolvedMajor.getId() : null;
        Long deptId = resolvedDept != null ? resolvedDept.getId() : null;
        Long classId = c != null ? c.getId() : null;
        String className = c != null ? c.getClassName() : null;
        String classCode = c != null ? c.getClassCode() : null;

        // Kiểm tra các trường hồ sơ bắt buộc theo UC-AUTH-05 (BUS-AUTH05-01)
        java.util.List<String> missingFields = new java.util.ArrayList<>();
        if (user.getFullName() == null || user.getFullName().trim().isEmpty()) {
            missingFields.add("fullName");
        }
        if (user.getUserCode() == null || user.getUserCode().trim().isEmpty()) {
            missingFields.add("userCode");
        }
        if (user.getDob() == null) {
            missingFields.add("dob");
        }
        if (user.getRole() == vn.edu.drl.backend.enu.Role.STUDENT
                || user.getRole() == vn.edu.drl.backend.enu.Role.CLASS_LEADER) {
            if (resolvedDept == null) missingFields.add("department");
            if (c == null) missingFields.add("classEntity");
            if (resolvedMajor == null) missingFields.add("major");
            if (cohort == null || cohort.trim().isEmpty()) missingFields.add("academicCohort");
        } else if (user.getRole() == vn.edu.drl.backend.enu.Role.DEAN) {
            if (resolvedDept == null) missingFields.add("department");
        }
        boolean profileCompleted = missingFields.isEmpty();

        String effectiveCode = user.getUserCode();
        if (effectiveCode == null || effectiveCode.trim().isEmpty()) {
            if (user.getRole() == vn.edu.drl.backend.enu.Role.DEAN) effectiveCode = "TK_CNTT";
            else if (user.getRole() == vn.edu.drl.backend.enu.Role.ADMIN) effectiveCode = "ADMIN01";
            else if (user.getRole() == vn.edu.drl.backend.enu.Role.CLASS_LEADER) effectiveCode = "LT2026001";
            else effectiveCode = "SV2026001";
        }

        String effectiveFaculty = deptName != null ? deptName : (user.getRole() == vn.edu.drl.backend.enu.Role.DEAN ? "Khoa Công nghệ Thông tin" : null);
        String effectiveDepartment = deptName != null ? deptName : (user.getRole() == vn.edu.drl.backend.enu.Role.ADMIN ? "Phòng Đào tạo & CTSV" : (user.getRole() == vn.edu.drl.backend.enu.Role.DEAN ? "Khoa Công nghệ Thông tin" : null));

        boolean isDefaultPassword = isUsingConfiguredDefaultPassword(user.getPasswordHash());
        boolean firstLogin = Boolean.TRUE.equals(user.getIsFirstLogin()) 
                || Boolean.TRUE.equals(user.getMustChangePassword()) 
                || isDefaultPassword;

        return vn.edu.drl.backend.dto.response.AuthUserResponse.builder()
            .id(user.getId())
            .userID(effectiveCode)
            .userCode(effectiveCode)
            .fullName(user.getFullName())
            .email(user.getEmail())
            .role(user.getRole().name())
            .positionTitle(user.getPositionTitle())
            .dob(user.getDob())
            .departmentId(deptId)
            .facultyName(effectiveFaculty)
            .departmentName(effectiveDepartment)
            .classId(classId)
            .className(className)
            .classCode(classCode)
            .majorId(majorId)
            .majorName(majorName)
            .academicCohort(cohort)
            .profileCompleted(profileCompleted)
            .missingProfileFields(missingFields)
            .signatureSpecimenUrl(user.getSignatureSpecimenUrl())
            .signatureHash(user.getSignatureHash())
            .signatureRegisteredAt(user.getSignatureRegisteredAt())
            .isSignatureLocked(
                user.getSignatureSpecimenUrl() != null && !user.getSignatureSpecimenUrl().trim().isEmpty()
                    ? (Boolean.TRUE.equals(user.getIsSignatureLocked())
                        || user.getSignatureUnlockedUntil() == null
                        || user.getSignatureUnlockedUntil().isBefore(java.time.Instant.now()))
                    : Boolean.TRUE.equals(user.getIsSignatureLocked())
            )
            .isFirstLogin(firstLogin)
            .mustChangePassword(firstLogin)
            .emailRemindersEnabled(!Boolean.FALSE.equals(user.getEmailRemindersEnabled()))
            .emailClassUpdatesEnabled(!Boolean.FALSE.equals(user.getEmailClassUpdatesEnabled()))
            .signatureUnlockedUntil(user.getSignatureUnlockedUntil())
            .build();
    }

    @Override
    public void forgotPassword(String email) {
        if (email == null || email.trim().isEmpty()) {
            throw new vn.edu.drl.backend.exception.BusinessException("Email không được để trống");
        }
        String normalizedEmail = email.trim().toLowerCase();
        java.util.Optional<User> userOpt = userRepository.findByEmailIgnoreCase(normalizedEmail);
        if (userOpt.isEmpty()) {
            // Bảo mật: không báo lỗi người dùng không tồn tại để tránh enumeration attack
            return;
        }

        User user = userOpt.get();
        boolean isDisabled = (user.getStatus() != null && user.getStatus() == 0)
                || Boolean.FALSE.equals(user.getIsActive());
        if (isDisabled) {
            // Bảo mật (NFR-SEC-02): không tiết lộ trạng thái tài khoản qua forgot-password
            return;
        }

        String token = java.util.UUID.randomUUID().toString().replace("-", "");
        String otp = String.format("%06d", new java.security.SecureRandom().nextInt(1000000));
        java.time.Instant expiresAt = java.time.Instant.now().plus(15, java.time.temporal.ChronoUnit.MINUTES);

        vn.edu.drl.backend.model.PasswordResetToken resetToken = vn.edu.drl.backend.model.PasswordResetToken.builder()
                .user(user)
                .token(token)
                .otp(otp)
                .expiresAt(expiresAt)
                .isUsed(false)
                .build();
        passwordResetTokenRepository.save(resetToken);

        emailService.sendPasswordResetEmail(user, otp, token);
    }

    @Override
    public void verifyResetOtp(String email, String otp) {
        if (email == null || email.trim().isEmpty() || otp == null || otp.trim().isEmpty()) {
            throw new vn.edu.drl.backend.exception.BusinessException("Vui lòng nhập đầy đủ email và mã OTP 6 chữ số");
        }
        User user = userRepository.findByEmailIgnoreCase(email.trim().toLowerCase()).orElse(null);
        vn.edu.drl.backend.model.PasswordResetToken resetToken = user != null
                ? passwordResetTokenRepository.findByUserIdAndOtpAndIsUsedFalse(user.getId(), otp.trim()).orElse(null)
                : null;
        if (resetToken == null) {
            throw new vn.edu.drl.backend.exception.BusinessException("Mã xác thực OTP không hợp lệ");
        }
        if (resetToken.getExpiresAt().isBefore(java.time.Instant.now())) {
            throw new vn.edu.drl.backend.exception.BusinessException("Mã xác thực OTP đã hết hạn (chỉ có hiệu lực trong 15 phút). Vui lòng yêu cầu gửi lại mã.");
        }
    }

    @Override
    public void resetPassword(vn.edu.drl.backend.dto.request.ResetPasswordRequest request) {
        if (request == null) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-010: Yêu cầu đặt lại mật khẩu không hợp lệ.");
        }
        String newPwd = request.getNewPassword() != null ? request.getNewPassword().trim() : "";
        boolean hasUpper = newPwd.chars().anyMatch(Character::isUpperCase);
        boolean hasLower = newPwd.chars().anyMatch(Character::isLowerCase);
        boolean hasDigit = newPwd.chars().anyMatch(Character::isDigit);
        if (newPwd.length() < 8 || !hasUpper || !hasLower || !hasDigit) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-010: Mật khẩu mới phải có tối thiểu 8 ký tự, gồm chữ hoa, chữ thường và chữ số.");
        }

        vn.edu.drl.backend.model.PasswordResetToken resetToken = null;

        // 1. Thử tìm bằng token từ link
        if (request.getToken() != null && !request.getToken().trim().isEmpty()) {
            resetToken = passwordResetTokenRepository.findByTokenAndIsUsedFalse(request.getToken().trim()).orElse(null);
        }

        // 2. Thử tìm bằng email + OTP
        if (resetToken == null && request.getEmail() != null && request.getOtp() != null) {
            User user = userRepository.findByEmailIgnoreCase(request.getEmail().trim().toLowerCase()).orElse(null);
            if (user != null) {
                resetToken = passwordResetTokenRepository.findByUserIdAndOtpAndIsUsedFalse(user.getId(), request.getOtp().trim()).orElse(null);
            }
        }

        if (resetToken == null) {
            throw new vn.edu.drl.backend.exception.BusinessException("Mã xác thực hoặc đường dẫn đặt lại mật khẩu không hợp lệ");
        }

        if (resetToken.getExpiresAt().isBefore(java.time.Instant.now())) {
            throw new vn.edu.drl.backend.exception.BusinessException("Yêu cầu đặt lại mật khẩu đã hết hạn (chỉ có hiệu lực trong 15 phút). Vui lòng yêu cầu lại.");
        }

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword().trim()));
        user.setMustChangePassword(false);
        user.setIsFirstLogin(false);
        user.setPasswordChangedAt(java.time.Instant.now());
        userRepository.save(user);

        resetToken.setIsUsed(true);
        passwordResetTokenRepository.save(resetToken);
    }

    @Override
    public void updateNotificationPreferences(Long userId, vn.edu.drl.backend.dto.request.NotificationPreferencesRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new vn.edu.drl.backend.exception.BusinessException("Không tìm thấy người dùng"));

        if (request.getEmailRemindersEnabled() != null) {
            user.setEmailRemindersEnabled(request.getEmailRemindersEnabled());
        }
        if (request.getEmailClassUpdatesEnabled() != null) {
            user.setEmailClassUpdatesEnabled(request.getEmailClassUpdatesEnabled());
        }
        userRepository.save(user);
    }

    @Override
    public void reportProfileError(Long userId, String fieldName, String description, String evidenceUrl) {
        if (fieldName == null || fieldName.trim().isEmpty() || description == null || description.trim().isEmpty()) {
            throw new vn.edu.drl.backend.exception.BusinessException("Vui lòng nhập trường thông tin bị sai và lý do điều chỉnh.");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new vn.edu.drl.backend.exception.BusinessException("Không tìm thấy người dùng"));
        if (profileErrorTicketRepository != null) {
            vn.edu.drl.backend.model.ProfileErrorTicket ticket = new vn.edu.drl.backend.model.ProfileErrorTicket();
            ticket.setUserId(userId);
            ticket.setFieldName(fieldName.trim());
            ticket.setDescription(description.trim());
            ticket.setEvidenceUrl(evidenceUrl);
            profileErrorTicketRepository.save(ticket);
        }
        if (notificationService != null) {
            try {
                java.util.List<User> admins = userRepository.findByRole(vn.edu.drl.backend.enu.Role.ADMIN);
                notificationService.createBatchNotifications(
                        admins,
                        "Yêu cầu điều chỉnh thông tin hồ sơ",
                        user.getFullName() + " (" + (user.getUserCode() != null ? user.getUserCode() : user.getEmail()) + ") báo sai sót trường: " + fieldName.trim(),
                        vn.edu.drl.backend.enu.NotificationType.SYSTEM,
                        "/admin/directory/users"
                );
            } catch (Exception ignored) {}
        }
    }

    @Override
    public vn.edu.drl.backend.dto.response.AuthUserResponse completeProfile(Long userId, String fullName, String dob) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new vn.edu.drl.backend.exception.BusinessException("Không tìm thấy người dùng"));
        if ((user.getFullName() == null || user.getFullName().trim().isEmpty()) && fullName != null && !fullName.trim().isEmpty()) {
            user.setFullName(fullName.trim());
        }
        if (user.getDob() == null && dob != null && !dob.trim().isEmpty()) {
            user.setDob(java.time.LocalDate.parse(dob.trim()));
        }
        userRepository.save(user);
        return me(userId);
    }

    private boolean isUsingConfiguredDefaultPassword(String passwordHash) {
        return configuredDefaultPassword != null
                && !configuredDefaultPassword.isBlank()
                && passwordHash != null
                && passwordEncoder.matches(configuredDefaultPassword, passwordHash);
    }
}
