package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.edu.drl.backend.dao.ClassRepository;
import vn.edu.drl.backend.dao.DepartmentRepository;
import vn.edu.drl.backend.dao.SemesterRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.model.ClassEntity;
import vn.edu.drl.backend.model.Department;
import vn.edu.drl.backend.model.Semester;
import vn.edu.drl.backend.model.User;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DataSeederTest {

    @Mock
    private DepartmentRepository departmentRepository;
    @Mock
    private ClassRepository classRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private SemesterRepository semesterRepository;
    @Mock
    private vn.edu.drl.backend.dao.MajorRepository majorRepository;
    @Mock
    private vn.edu.drl.backend.dao.SignatureLogRepository signatureLogRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private DataSeeder dataSeeder;

    @Test
    void run_WhenDBEmpty_ShouldSeedData() throws Exception {
        when(departmentRepository.count()).thenReturn(0L);
        when(departmentRepository.save(any(Department.class))).thenReturn(new Department());
        when(classRepository.save(any(ClassEntity.class))).thenReturn(new ClassEntity());
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");

        dataSeeder.run();

        verify(departmentRepository, times(1)).save(any(Department.class));
        verify(classRepository, times(1)).save(any(ClassEntity.class));
        verify(semesterRepository, times(1)).save(any(Semester.class));
        verify(userRepository, times(4)).save(any(User.class)); // 4 role
    }

    @Test
    void run_WhenDBNotEmpty_ShouldNotSeedData() throws Exception {
        when(departmentRepository.count()).thenReturn(1L);

        dataSeeder.run();

        verify(departmentRepository, times(0)).save(any(Department.class));
        verify(userRepository, times(0)).save(any(User.class));
    }

    @Test
    void run_WhenDBNotEmpty_AutoHealsClassesUsersAndSignatureLogs() throws Exception {
        Department dept = new Department();
        dept.setId(1L);
        vn.edu.drl.backend.model.Major major = new vn.edu.drl.backend.model.Major();
        major.setId(2L);
        ClassEntity cls = new ClassEntity();
        cls.setId(3L);
        cls.setAcademicCohort("2023");

        User u1 = new User(); u1.setId(10L); u1.setRole(vn.edu.drl.backend.enu.Role.STUDENT); u1.setIsSignatureLocked(true);
        User u2 = new User(); u2.setId(11L); u2.setRole(vn.edu.drl.backend.enu.Role.CLASS_LEADER);
        User u3 = new User(); u3.setId(12L); u3.setRole(vn.edu.drl.backend.enu.Role.DEAN);
        User u4 = new User(); u4.setId(13L); u4.setRole(vn.edu.drl.backend.enu.Role.ADMIN);
        User u5 = new User(); u5.setId(14L); u5.setRole(vn.edu.drl.backend.enu.Role.CLASS_LEADER); u5.setPositionTitle("Lớp phó");

        vn.edu.drl.backend.model.ScoreForm submittedForm = new vn.edu.drl.backend.model.ScoreForm();
        submittedForm.setStatus(vn.edu.drl.backend.enu.ScoreFormStatus.SUBMITTED);
        vn.edu.drl.backend.model.SignatureLog prematureLog = new vn.edu.drl.backend.model.SignatureLog();
        prematureLog.setScoreForm(submittedForm);
        prematureLog.setSignOrder(2);

        when(departmentRepository.count()).thenReturn(1L);
        when(departmentRepository.findAll()).thenReturn(java.util.List.of(dept));
        lenient().when(majorRepository.findAll()).thenReturn(java.util.List.of(major));
        when(classRepository.findAll()).thenReturn(java.util.List.of(cls));
        when(userRepository.findAll()).thenReturn(java.util.List.of(u1, u2, u3, u4, u5));
        when(signatureLogRepository.findAll()).thenReturn(java.util.List.of(prematureLog));

        dataSeeder.run();

        assertEquals("2023 - 2027", cls.getAcademicCohort());
        assertEquals("SV2026001", u1.getUserCode());
        assertFalse(u1.getIsSignatureLocked());
        verify(classRepository).save(cls);
        verify(signatureLogRepository).delete(prematureLog);
    }

    @Test
    void run_WhenDemoAccountsExist_EnforcesHardcodedDemoPassword() throws Exception {
        Department dept = new Department();
        dept.setId(1L);
        ClassEntity cls = new ClassEntity();
        cls.setId(3L);
        cls.setAcademicCohort("2023 - 2027");
        cls.setDepartment(dept);

        User admin = new User(); admin.setId(1L); admin.setEmail("admin@drl.edu.vn"); admin.setRole(vn.edu.drl.backend.enu.Role.ADMIN); admin.setUserCode("ADMIN01"); admin.setDepartment(dept); admin.setPasswordHash("old-hash");
        User dean = new User(); dean.setId(2L); dean.setEmail("dean@drl.edu.vn"); dean.setRole(vn.edu.drl.backend.enu.Role.DEAN); dean.setUserCode("TK_CNTT"); dean.setDepartment(dept); dean.setPasswordHash("old-hash");
        User leader = new User(); leader.setId(3L); leader.setEmail("leader@drl.edu.vn"); leader.setRole(vn.edu.drl.backend.enu.Role.CLASS_LEADER); leader.setUserCode("LT2026001"); leader.setClassEntity(cls); leader.setDob(java.time.LocalDate.of(2004, 9, 15)); leader.setPasswordHash("old-hash");
        User student = new User(); student.setId(4L); student.setEmail("student@drl.edu.vn"); student.setRole(vn.edu.drl.backend.enu.Role.STUDENT); student.setUserCode("SV2026001"); student.setClassEntity(cls); student.setDob(java.time.LocalDate.of(2004, 9, 15)); student.setPasswordHash("old-hash");

        when(departmentRepository.count()).thenReturn(1L);
        when(departmentRepository.findAll()).thenReturn(java.util.List.of(dept));
        when(classRepository.findAll()).thenReturn(java.util.List.of(cls));
        when(userRepository.findAll()).thenReturn(java.util.List.of(admin, dean, leader, student));
        when(passwordEncoder.matches("123456ABc@", "old-hash")).thenReturn(false);
        when(passwordEncoder.encode("123456ABc@")).thenReturn("demo-hashed");

        dataSeeder.run();

        assertEquals("demo-hashed", admin.getPasswordHash());
        assertEquals("demo-hashed", dean.getPasswordHash());
        assertEquals("demo-hashed", leader.getPasswordHash());
        assertEquals("demo-hashed", student.getPasswordHash());
        verify(userRepository, times(4)).save(any(User.class));
    }
}
