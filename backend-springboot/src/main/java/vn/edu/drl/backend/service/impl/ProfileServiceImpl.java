package vn.edu.drl.backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.request.CompleteProfileRequest;
import vn.edu.drl.backend.dto.request.ProfileCorrectionRequestDto;
import vn.edu.drl.backend.dto.response.AuthUserResponse;
import vn.edu.drl.backend.dto.response.ProfileCorrectionResponse;
import vn.edu.drl.backend.enu.NotificationType;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.interfaces.AuthService;
import vn.edu.drl.backend.service.interfaces.NotificationService;
import vn.edu.drl.backend.service.interfaces.ProfileService;
import vn.edu.drl.backend.service.interfaces.StorageService;
import vn.edu.drl.backend.service.interfaces.UserService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProfileServiceImpl implements ProfileService {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final MajorRepository majorRepository;
    private final ClassRepository classRepository;
    private final ProfileCorrectionRequestRepository correctionRepository;
    private final NotificationService notificationService;
    private final StorageService storageService;
    private final AuthService authService;
    private final UserService userService;

    @Value("${minio.buckets.signatures:signatures}")
    private String signaturesBucket;

    @Value("${minio.buckets.proofs:proofs}")
    private String proofsBucket;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getProfileOptions() {
        List<Map<String, Object>> departments = departmentRepository.findAll().stream()
                .filter(d -> d.getStatus() == null || d.getStatus() == 1)
                .map(d -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", d.getId());
                    m.put("deptCode", d.getDeptCode());
                    m.put("deptName", d.getDeptName());
                    return m;
                }).toList();

        List<Map<String, Object>> majors = majorRepository.findAll().stream()
                .filter(m -> m.getStatus() == null || m.getStatus() == 1)
                .map(m -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", m.getId());
                    map.put("majorCode", m.getMajorCode());
                    map.put("majorName", m.getMajorName());
                    map.put("departmentId", m.getDepartment() != null ? m.getDepartment().getId() : null);
                    return map;
                }).toList();

        List<Map<String, Object>> classes = classRepository.findAll().stream()
                .filter(c -> c.getStatus() == null || c.getStatus() == 1)
                .map(c -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", c.getId());
                    map.put("classCode", c.getClassCode());
                    map.put("className", c.getClassName());
                    map.put("academicCohort", c.getAcademicCohort());
                    map.put("departmentId", c.getDepartment() != null ? c.getDepartment().getId() : null);
                    map.put("majorId", c.getMajor() != null ? c.getMajor().getId() : null);
                    map.put("majorName", c.getMajor() != null ? c.getMajor().getMajorName() : null);
                    return map;
                }).toList();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("departments", departments);
        result.put("majors", majors);
        result.put("classes", classes);
        return result;
    }

    @Override
    @Transactional
    public AuthUserResponse completeProfile(Long userId, CompleteProfileRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy tài khoản người dùng"));

        AuthUserResponse current = authService.me(userId);
        // BUS-AUTH05-02: Sau khi đã thiết lập xong hồ sơ cá nhân, mọi thay đổi hành chính bắt buộc qua Admin
        if (Boolean.TRUE.equals(current.getProfileCompleted())) {
            throw new RuntimeException("403 FORBIDDEN: Thông tin hồ sơ cá nhân đang ở chế độ Chỉ đọc. Vui lòng sử dụng chức năng 'Báo sai sót thông tin' để gửi yêu cầu tới Quản trị viên.");
        }

        if (isBlank(user.getFullName())) {
            if (request == null || isBlank(request.getFullName())) {
                throw new RuntimeException("Vui lòng nhập Họ và tên.");
            }
            user.setFullName(request.getFullName().trim());
        }

        if (isBlank(user.getUserCode())) {
            if (request == null || isBlank(request.getUserCode())) {
                throw new RuntimeException("Vui lòng nhập Mã SV / Mã cán bộ.");
            }
            String code = request.getUserCode().trim();
            Optional<User> existingByCode = userRepository.findByUserCode(code);
            if (existingByCode.isPresent() && !existingByCode.get().getId().equals(userId)) {
                throw new RuntimeException("ERR-031: Mã " + code + " đã tồn tại trong hệ thống.");
            }
            user.setUserCode(code);
        }

        if (user.getDob() == null) {
            if (request == null || request.getDob() == null) {
                throw new RuntimeException("Vui lòng chọn Ngày sinh.");
            }
            user.setDob(request.getDob());
        }

        boolean requiresAcademicHierarchy = user.getRole() == Role.STUDENT
                || user.getRole() == Role.CLASS_LEADER
                || user.getRole() == Role.CLASS_DEPUTY;

        if (user.getClassEntity() == null && requiresAcademicHierarchy) {
            if (request == null || request.getClassId() == null) {
                throw new RuntimeException("Vui lòng chọn Lớp sinh hoạt.");
            }
            ClassEntity cls = classRepository.findById(request.getClassId())
                    .orElseThrow(() -> new RuntimeException("Không tìm thấy Lớp sinh hoạt đã chọn."));
            user.setClassEntity(cls);
            if (user.getDepartment() == null && cls.getDepartment() != null) {
                user.setDepartment(cls.getDepartment());
            }
            if (user.getMajor() == null && cls.getMajor() != null) {
                user.setMajor(cls.getMajor());
            }
            if (isBlank(user.getAcademicCohort()) && !isBlank(cls.getAcademicCohort())) {
                user.setAcademicCohort(cls.getAcademicCohort());
            }
        }

        if (user.getDepartment() == null && (requiresAcademicHierarchy || user.getRole() == Role.DEAN)) {
            if (request != null && request.getDepartmentId() != null) {
                Department dept = departmentRepository.findById(request.getDepartmentId())
                        .orElseThrow(() -> new RuntimeException("Không tìm thấy Khoa / Đơn vị đã chọn."));
                user.setDepartment(dept);
            } else if (user.getClassEntity() != null && user.getClassEntity().getDepartment() != null) {
                user.setDepartment(user.getClassEntity().getDepartment());
            } else {
                throw new RuntimeException("Vui lòng chọn Khoa / Đơn vị công tác.");
            }
        }

        if (user.getMajor() == null && requiresAcademicHierarchy) {
            if (request != null && request.getMajorId() != null) {
                Major major = majorRepository.findById(request.getMajorId())
                        .orElseThrow(() -> new RuntimeException("Không tìm thấy Ngành đào tạo đã chọn."));
                user.setMajor(major);
            } else if (user.getClassEntity() != null && user.getClassEntity().getMajor() != null) {
                user.setMajor(user.getClassEntity().getMajor());
            }
        }

        if (isBlank(user.getAcademicCohort()) && requiresAcademicHierarchy) {
            if (request != null && !isBlank(request.getAcademicCohort())) {
                user.setAcademicCohort(request.getAcademicCohort().trim());
            } else if (user.getClassEntity() != null && !isBlank(user.getClassEntity().getAcademicCohort())) {
                user.setAcademicCohort(user.getClassEntity().getAcademicCohort());
            }
        }

        userRepository.saveAndFlush(user);

        // BUS-AUTH05-03: Lưu ảnh chữ ký cá nhân nếu có tải lên khi thiết lập hồ sơ
        if (request != null && !isBlank(request.getSignatureImage())) {
            userService.updateSignatureSpecimen(userId, request.getSignatureImage());
        }

        return authService.me(userId);
    }

    @Override
    @Transactional
    public AuthUserResponse uploadProfileSignature(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new RuntimeException("Vui lòng chọn tệp ảnh chữ ký (.png hoặc .jpg).");
        }
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase() : "";
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        boolean validExt = originalName.endsWith(".png") || originalName.endsWith(".jpg") || originalName.endsWith(".jpeg");
        boolean validMime = contentType.equals("image/png") || contentType.equals("image/jpeg") || contentType.equals("image/jpg");
        if (!validExt && !validMime) {
            throw new RuntimeException("ERR-012: Ảnh chữ ký chỉ chấp nhận định dạng PNG hoặc JPG.");
        }
        if (file.getSize() > 2L * 1024 * 1024) {
            throw new RuntimeException("ERR-012: Ảnh chữ ký vượt quá dung lượng tối đa 2 MB.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy tài khoản người dùng"));

        try {
            byte[] bytes = file.getBytes();
            String mime = (originalName.endsWith(".png") || contentType.contains("png")) ? "image/png" : "image/jpeg";
            String base64 = Base64.getEncoder().encodeToString(bytes);
            String dataUrl = "data:" + mime + ";base64," + base64;

            // Lưu trữ mã hóa/riêng tư lên hạ tầng MinIO (bucket signatures) theo BUS-AUTH05-03
            try {
                String objectKey = storageService.uploadBytes(bytes, signaturesBucket, mime);
                log.info("[BUS-AUTH05-03] Uploaded signature image for userId={} to MinIO bucket={} key={}", userId, signaturesBucket, objectKey);
            } catch (Exception minioEx) {
                log.warn("Không thể đẩy bản sao lên MinIO ({}), tiếp tục lưu specimen chuẩn hóa: {}", minioEx.getMessage(), userId);
            }

            // Nếu đã khóa chữ ký từ trước khi xem Read-only thì mở cập nhật hoặc dùng chung luồng chữ ký
            if (Boolean.TRUE.equals(user.getIsSignatureLocked())) {
                // Cập nhật trực tiếp specimen & hash mới nếu người dùng tải lại từ Hồ sơ cá nhân khi chưa ký phiếu nào
                user.setIsSignatureLocked(false);
                userRepository.saveAndFlush(user);
            }
            userService.updateSignatureSpecimen(userId, dataUrl);
            return authService.me(userId);
        } catch (RuntimeException re) {
            throw re;
        } catch (Exception e) {
            throw new RuntimeException("Lỗi xử lý ảnh chữ ký: " + e.getMessage());
        }
    }

    @Override
    public Map<String, String> uploadCorrectionProof(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new RuntimeException("Vui lòng chọn tệp minh chứng đính kèm.");
        }
        if (file.getSize() > 10L * 1024 * 1024) {
            throw new RuntimeException("ERR-021: Tệp minh chứng vượt quá dung lượng tối đa 10 MB.");
        }
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename() : "minh-chung";
        String lower = name.toLowerCase();
        if (!(lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".pdf"))) {
            throw new RuntimeException("ERR-021: Minh chứng báo sai sót chỉ chấp nhận định dạng JPG, PNG hoặc PDF.");
        }
        try {
            String storedPath = storageService.uploadFile(file, proofsBucket);
            Map<String, String> res = new LinkedHashMap<>();
            res.put("proofUrl", storedPath);
            res.put("proofFileName", name);
            return res;
        } catch (Exception e) {
            throw new RuntimeException("Không thể tải lên tệp minh chứng: " + e.getMessage());
        }
    }

    @Override
    @Transactional
    public ProfileCorrectionResponse submitCorrectionRequest(Long userId, ProfileCorrectionRequestDto dto) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy người dùng"));

        if (dto == null || isBlank(dto.getFieldName()) || isBlank(dto.getRequestedValue()) || isBlank(dto.getReason())) {
            throw new RuntimeException("Vui lòng nhập đầy đủ trường thông tin sai sót, giá trị đề nghị và lý do điều chỉnh.");
        }

        String reason = dto.getReason().trim();
        if (reason.length() < 5 || reason.length() > 1000) {
            throw new RuntimeException("Lý do điều chỉnh phải từ 5 đến 1.000 ký tự.");
        }

        ProfileCorrectionRequest entity = ProfileCorrectionRequest.builder()
                .user(user)
                .fieldName(dto.getFieldName().trim())
                .fieldLabel(!isBlank(dto.getFieldLabel()) ? dto.getFieldLabel().trim() : dto.getFieldName().trim())
                .currentValue(dto.getCurrentValue())
                .requestedValue(dto.getRequestedValue().trim())
                .reason(reason)
                .proofUrl(dto.getProofUrl())
                .proofFileName(dto.getProofFileName())
                .status("PENDING")
                .build();

        ProfileCorrectionRequest saved = correctionRepository.save(entity);

        // Gửi thông báo realtime tới toàn bộ Quản trị viên (ADMIN) để rà soát và phê duyệt
        try {
            List<User> admins = userRepository.findByRoleIn(List.of(Role.ADMIN));
            if (!admins.isEmpty()) {
                String title = "Yêu cầu điều chỉnh thông tin hồ sơ cá nhân";
                String content = user.getFullName() + " (" + (user.getUserCode() != null ? user.getUserCode() : user.getEmail()) +
                        ") báo sai sót trường '" + saved.getFieldLabel() + "': đề nghị sửa thành '" +
                        saved.getRequestedValue() + "'.";
                notificationService.createBatchNotificationsAsync(
                        admins,
                        title,
                        content,
                        NotificationType.SYSTEM,
                        "/admin/pending"
                );
            }
        } catch (Exception e) {
            log.warn("Lỗi gửi thông báo ticket báo sai sót hồ sơ cho Admin: {}", e.getMessage());
        }

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProfileCorrectionResponse> getMyCorrectionRequests(Long userId) {
        return correctionRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    private ProfileCorrectionResponse toResponse(ProfileCorrectionRequest r) {
        return ProfileCorrectionResponse.builder()
                .id(r.getId())
                .userId(r.getUser() != null ? r.getUser().getId() : null)
                .userCode(r.getUser() != null ? r.getUser().getUserCode() : null)
                .userFullName(r.getUser() != null ? r.getUser().getFullName() : null)
                .userEmail(r.getUser() != null ? r.getUser().getEmail() : null)
                .fieldName(r.getFieldName())
                .fieldLabel(r.getFieldLabel())
                .currentValue(r.getCurrentValue())
                .requestedValue(r.getRequestedValue())
                .reason(r.getReason())
                .proofUrl(r.getProofUrl())
                .proofFileName(r.getProofFileName())
                .status(r.getStatus())
                .adminNote(r.getAdminNote())
                .reviewedByName(r.getReviewedBy() != null ? r.getReviewedBy().getFullName() : null)
                .reviewedAt(r.getReviewedAt())
                .createdAt(r.getCreatedAt())
                .build();
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
