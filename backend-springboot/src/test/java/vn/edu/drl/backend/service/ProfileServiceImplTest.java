package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.request.CompleteProfileRequest;
import vn.edu.drl.backend.dto.request.ProfileCorrectionRequestDto;
import vn.edu.drl.backend.dto.response.AuthUserResponse;
import vn.edu.drl.backend.dto.response.ProfileCorrectionResponse;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.impl.ProfileServiceImpl;
import vn.edu.drl.backend.service.interfaces.AuthService;
import vn.edu.drl.backend.service.interfaces.NotificationService;
import vn.edu.drl.backend.service.interfaces.StorageService;
import vn.edu.drl.backend.service.interfaces.UserService;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProfileServiceImplTest {

    @Mock private UserRepository userRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private MajorRepository majorRepository;
    @Mock private ClassRepository classRepository;
    @Mock private ProfileCorrectionRequestRepository correctionRepository;
    @Mock private NotificationService notificationService;
    @Mock private StorageService storageService;
    @Mock private AuthService authService;
    @Mock private UserService userService;

    @InjectMocks
    private ProfileServiceImpl profileService;

    private User student;
    private Department dept;
    private Major major;
    private ClassEntity classEntity;

    @BeforeEach
    void setUp() {
        dept = new Department();
        dept.setId(1L);
        dept.setDeptCode("CNTT");
        dept.setDeptName("Khoa Công nghệ Thông tin");

        major = new Major();
        major.setId(2L);
        major.setMajorCode("BCSE");
        major.setMajorName("Khoa học máy tính");
        major.setDepartment(dept);

        classEntity = new ClassEntity();
        classEntity.setId(3L);
        classEntity.setClassCode("BCSE2023");
        classEntity.setClassName("Lớp BCSE2023");
        classEntity.setDepartment(dept);
        classEntity.setMajor(major);
        classEntity.setAcademicCohort("K23");

        student = new User();
        student.setId(10L);
        student.setEmail("sv01@vju.ac.vn");
        student.setRole(Role.STUDENT);
    }

    @Test
    void completeProfile_whenIncomplete_savesMandatoryFieldsAndReturnsCompletedUser() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(authService.me(10L)).thenReturn(
                AuthUserResponse.builder().id(10L).profileCompleted(false).build(),
                AuthUserResponse.builder().id(10L).profileCompleted(true).userCode("23BCSE001").fullName("Nguyễn Văn A").build()
        );
        when(userRepository.findByUserCode("23BCSE001")).thenReturn(Optional.empty());
        when(classRepository.findById(3L)).thenReturn(Optional.of(classEntity));

        CompleteProfileRequest req = new CompleteProfileRequest();
        req.setFullName("Nguyễn Văn A");
        req.setUserCode("23BCSE001");
        req.setDob(LocalDate.of(2005, 5, 10));
        req.setClassId(3L);

        AuthUserResponse res = profileService.completeProfile(10L, req);

        assertTrue(res.getProfileCompleted());
        assertEquals("23BCSE001", student.getUserCode());
        assertEquals("Nguyễn Văn A", student.getFullName());
        assertEquals(dept, student.getDepartment());
        assertEquals(major, student.getMajor());
        assertEquals("K23", student.getAcademicCohort());
        verify(userRepository, times(1)).saveAndFlush(student);
    }

    @Test
    void completeProfile_whenAlreadyCompleted_throwsReadOnlyForbidden() {
        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(authService.me(10L)).thenReturn(AuthUserResponse.builder().id(10L).profileCompleted(true).build());

        CompleteProfileRequest req = new CompleteProfileRequest();
        req.setFullName("Cố tình sửa");

        RuntimeException ex = assertThrows(RuntimeException.class, () -> profileService.completeProfile(10L, req));
        assertTrue(ex.getMessage().contains("403 FORBIDDEN"));
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void uploadProfileSignature_invalidFormat_throwsErr012() {
        MockMultipartFile badFile = new MockMultipartFile("file", "sig.pdf", "application/pdf", new byte[]{1, 2, 3});
        RuntimeException ex = assertThrows(RuntimeException.class, () -> profileService.uploadProfileSignature(10L, badFile));
        assertTrue(ex.getMessage().contains("ERR-012"));
    }

    @Test
    void uploadProfileSignature_validPng_storesToMinioAndUpdatesSpecimen() throws Exception {
        MockMultipartFile pngFile = new MockMultipartFile("file", "sig.png", "image/png", new byte[]{1, 2, 3, 4});
        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(storageService.uploadBytes(any(), any(), eq("image/png"))).thenReturn("signatures/uuid.png");
        when(authService.me(10L)).thenReturn(AuthUserResponse.builder().id(10L).profileCompleted(true).build());

        AuthUserResponse res = profileService.uploadProfileSignature(10L, pngFile);

        assertNotNull(res);
        verify(storageService, times(1)).uploadBytes(any(), any(), eq("image/png"));
        verify(userService, times(1)).updateSignatureSpecimen(eq(10L), startsWith("data:image/png;base64,"));
    }

    @Test
    void submitCorrectionRequest_savesTicketAndNotifiesAdmins() {
        student.setFullName("Nguyễn Văn A");
        student.setUserCode("23BCSE001");
        User admin = new User();
        admin.setId(1L);
        admin.setRole(Role.ADMIN);

        when(userRepository.findById(10L)).thenReturn(Optional.of(student));
        when(correctionRepository.save(any(ProfileCorrectionRequest.class))).thenAnswer(inv -> {
            ProfileCorrectionRequest r = inv.getArgument(0);
            r.setId(99L);
            return r;
        });
        when(userRepository.findByRoleIn(List.of(Role.ADMIN))).thenReturn(List.of(admin));

        ProfileCorrectionRequestDto dto = new ProfileCorrectionRequestDto();
        dto.setFieldName("dob");
        dto.setFieldLabel("Ngày sinh");
        dto.setCurrentValue("2004-09-15");
        dto.setRequestedValue("2004-09-16");
        dto.setReason("Sai ngày sinh so với CCCD và giấy khai sinh.");

        ProfileCorrectionResponse resp = profileService.submitCorrectionRequest(10L, dto);

        assertEquals(99L, resp.getId());
        assertEquals("PENDING", resp.getStatus());
        assertEquals("dob", resp.getFieldName());
        verify(notificationService, times(1)).createBatchNotificationsAsync(eq(List.of(admin)), anyString(), anyString(), any(), eq("/admin/pending"));
    }
}
