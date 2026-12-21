package vn.edu.drl.backend.service;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.request.UserRequest;
import vn.edu.drl.backend.dto.response.UserResponse;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.exception.BusinessException;
import vn.edu.drl.backend.hibernateDao.UserHibernateDao;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.engine.ImageConversionUtils;
import vn.edu.drl.backend.service.impl.UserServiceImpl;
import vn.edu.drl.backend.service.interfaces.EmailService;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock private UserRepository repository;
    @Mock private UserHibernateDao hibernateDao;
    @Mock private DepartmentRepository deptRepo;
    @Mock private MajorRepository majorRepo;
    @Mock private ClassRepository classRepo;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private SignatureLogRepository signatureLogRepository;
    @Mock private EmailService emailService;

    @InjectMocks
    private UserServiceImpl service;

    private User user;
    private ClassEntity cls;
    private Department dept;
    private Major major;

    @BeforeEach
    void setUp() {
        dept = new Department();
        dept.setId(1L);
        dept.setDeptCode("CNTT");
        dept.setDeptName("CNTT");

        major = new Major();
        major.setId(2L);
        major.setMajorCode("BCSE");
        major.setDepartment(dept);

        cls = new ClassEntity();
        cls.setId(3L);
        cls.setClassCode("IT01");
        cls.setClassName("IT 01");
        cls.setAcademicCohort("2023-2027");
        cls.setMajor(major);
        cls.setDepartment(dept);

        user = new User();
        user.setId(10L);
        user.setUserCode("SV001");
        user.setEmail("sv001@vju.ac.vn");
        user.setFullName("Sinh Vien 1");
        user.setRole(Role.STUDENT);
        user.setStatus(1);
        user.setIsActive(true);
        user.setClassEntity(cls);
        user.setDepartment(dept);
        user.setMajor(major);
    }

    @Test
    void crudAndFilterAndToggleStatus() {
        when(repository.findAll(any(Sort.class))).thenReturn(List.of(user));
        assertEquals(1, service.findAll().size());

        when(hibernateDao.filterUsers(1L, 3L, "2023-2027", "STUDENT")).thenReturn(List.of(user));
        assertEquals(1, service.findUsers(1L, 3L, "2023-2027", "STUDENT").size());

        UserRequest req = new UserRequest();
        req.setUserCode("SV002");
        req.setEmail("sv002@vju.ac.vn");
        req.setFullName("SV 2");
        req.setRole("STUDENT");
        req.setClassId(3L);
        req.setMajorId(2L);

        when(repository.findByUserCode("SV002")).thenReturn(Optional.empty());
        when(repository.findByEmail("sv002@vju.ac.vn")).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        when(majorRepo.findById(2L)).thenReturn(Optional.of(major));
        when(classRepo.findById(3L)).thenReturn(Optional.of(cls));
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse created = service.create(req);
        assertEquals("SV002", created.getUserCode());

        // Student without classId throws
        req.setClassId(null);
        assertThrows(BusinessException.class, () -> service.create(req));

        // Update
        req.setClassId(3L);
        req.setUserCode("SV001");
        req.setEmail("sv001@vju.ac.vn");
        when(repository.findById(10L)).thenReturn(Optional.of(user));
        when(repository.findByUserCode("SV001")).thenReturn(Optional.of(user));
        when(repository.findByEmail("sv001@vju.ac.vn")).thenReturn(Optional.of(user));
        UserResponse updated = service.update(10L, req);
        assertEquals("SV001", updated.getUserCode());

        // Update with ADMIN role & null major/dept/class
        req.setRole("ADMIN");
        req.setMajorId(null);
        req.setClassId(null);
        req.setStatus(1);
        UserResponse updatedAdmin = service.update(10L, req);
        assertEquals(Role.ADMIN, updatedAdmin.getRole());

        // Duplicate userCode & email on create
        when(repository.findByUserCode("SV001")).thenReturn(Optional.of(user));
        assertThrows(BusinessException.class, () -> service.create(req));
        when(repository.findByUserCode("NEW99")).thenReturn(Optional.empty());
        req.setUserCode("NEW99");
        when(repository.findByEmail("sv001@vju.ac.vn")).thenReturn(Optional.of(user));
        assertThrows(BusinessException.class, () -> service.create(req));

        // Create DEAN with deptId only and null role fallback
        UserRequest deptReq = new UserRequest();
        deptReq.setUserCode("DEAN_DEPT");
        deptReq.setEmail("deandept@vju.ac.vn");
        deptReq.setFullName("Dean Dept");
        deptReq.setRole("DEAN");
        deptReq.setDeptId(1L);
        when(repository.findByUserCode("DEAN_DEPT")).thenReturn(Optional.empty());
        when(repository.findByEmail("deandept@vju.ac.vn")).thenReturn(Optional.empty());
        when(deptRepo.findById(1L)).thenReturn(Optional.of(dept));
        assertEquals(Role.DEAN, service.create(deptReq).getRole());

        // Toggle status 1 -> 0 -> 1
        UserResponse toggled = service.toggleStatus(10L);
        assertEquals(0, toggled.getStatus());
        UserResponse toggledBack = service.toggleStatus(10L);
        assertEquals(1, toggledBack.getStatus());

        // Not found on update / toggleStatus / updateSignature
        when(repository.findById(999L)).thenReturn(Optional.empty());
        assertThrows(BusinessException.class, () -> service.update(999L, req));
        assertThrows(RuntimeException.class, () -> service.toggleStatus(999L));
        assertThrows(RuntimeException.class, () -> service.updateSignatureSpecimen(999L, "sig"));
    }

    @Test
    void excelTemplateImportAndExport() throws Exception {
        assertTrue(service.generateExcelTemplate().length > 0);

        when(hibernateDao.filterUsers(null, null, null, null)).thenReturn(List.of(user));
        assertTrue(service.exportToExcel(null, null, null, null).length > 0);

        byte[] excelBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet();
            s.createRow(0).createCell(0).setCellValue("H");
            Row r1 = s.createRow(1);
            r1.createCell(0).setCellValue("SV999");
            r1.createCell(1).setCellValue("New Student");
            r1.createCell(2).setCellValue("2005-05-01");
            r1.createCell(3).setCellValue("sv999@vju.ac.vn");
            r1.createCell(4).setCellValue("STUDENT");
            r1.createCell(5).setCellValue("BCSE");
            r1.createCell(6).setCellValue("CNTT");
            r1.createCell(7).setCellValue("");
            r1.createCell(8).setCellValue("IT01");
            r1.createCell(9).setCellValue("2023-2027");
            r1.createCell(10).setCellValue("1");

            Row r2 = s.createRow(2);
            r2.createCell(0).setCellValue("");
            r2.createCell(1).setCellValue("No Email");
            r2.createCell(3).setCellValue("");

            Row r3 = s.createRow(3);
            r3.createCell(0).setCellValue("SV999"); // duplicate code in file
            r3.createCell(1).setCellValue("Dup");
            r3.createCell(3).setCellValue("sv999@vju.ac.vn"); // duplicate email in file
            r3.createCell(4).setCellValue("STUDENT");

            Row r4 = s.createRow(4);
            r4.createCell(0).setCellValue("SV998");
            r4.createCell(1).setCellValue("Bad Date");
            r4.createCell(2).setCellValue("not-a-date");
            r4.createCell(3).setCellValue("bad-email");
            r4.createCell(4).setCellValue("STUDENT");

            Row r5 = s.createRow(5);
            r5.createCell(0).setCellValue("DEAN99");
            r5.createCell(1).setCellValue("Dean 99");
            r5.createCell(3).setCellValue("dean99@vju.ac.vn");
            r5.createCell(4).setCellValue("DEAN");
            r5.createCell(6).setCellValue("CNTT");
            r5.createCell(10).setCellValue("0");

            wb.write(out);
            excelBytes = out.toByteArray();
        }

        when(repository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(repository.findByUserCode(anyString())).thenReturn(Optional.empty());
        when(passwordEncoder.encode(anyString())).thenReturn("hashed");
        when(majorRepo.findByMajorCode("BCSE")).thenReturn(Optional.of(major));
        lenient().when(deptRepo.findByDeptCode("CNTT")).thenReturn(Optional.of(dept));
        when(classRepo.findByClassCode("IT01")).thenReturn(Optional.of(cls));

        MockMultipartFile file = new MockMultipartFile("file", "users.xlsx", "application/octet-stream", excelBytes);
        Map<String, Object> res = service.importFromExcel(file, false);
        assertEquals(3, res.get("validRows"));
        assertEquals(2, res.get("invalidRows"));
        verify(repository).saveAll(anyList());

        // Dynamic header mapping import (preview=true)
        byte[] dynBytes;
        try (XSSFWorkbook wb2 = new XSSFWorkbook(); ByteArrayOutputStream out2 = new ByteArrayOutputStream()) {
            Sheet s2 = wb2.createSheet();
            Row h = s2.createRow(0);
            String[] hdrs = {"Mã người dùng *", "Họ và tên *", "Ngày sinh", "Email *", "Vai trò *", "Mã ngành", "Mã khoa", "Mã phòng ban", "Mã lớp", "Niên khóa", "Trạng thái"};
            for (int i = 0; i < hdrs.length; i++) h.createCell(i).setCellValue(hdrs[i]);
            Row r = s2.createRow(1);
            r.createCell(0).setCellValue("SV888");
            r.createCell(1).setCellValue("Dyn Student");
            r.createCell(2).setCellValue("15/10/2005");
            r.createCell(3).setCellValue("dyn@vju.ac.vn");
            r.createCell(4).setCellValue("STUDENT");
            r.createCell(5).setCellValue("BCSE");
            r.createCell(6).setCellValue("CNTT");
            r.createCell(8).setCellValue("IT01");
            r.createCell(9).setCellValue("2023-2027");
            r.createCell(10).setCellValue("1");
            wb2.write(out2);
            dynBytes = out2.toByteArray();
        }
        MockMultipartFile dynFile = new MockMultipartFile("file", "dyn.xlsx", "application/octet-stream", dynBytes);
        assertEquals(1, service.importFromExcel(dynFile, true).get("validRows"));

        // Empty excel
        byte[] emptyBytes;
        try (XSSFWorkbook wb3 = new XSSFWorkbook(); ByteArrayOutputStream out3 = new ByteArrayOutputStream()) {
            wb3.createSheet().createRow(0).createCell(0).setCellValue("H");
            wb3.write(out3);
            emptyBytes = out3.toByteArray();
        }
        assertEquals(0, service.importFromExcel(new MockMultipartFile("file", "empty.xlsx", "application/octet-stream", emptyBytes), true).get("validRows"));

        // 9-column legacy format + existing email/code in DB + STUDENT missing class
        byte[] legBytes;
        try (XSSFWorkbook wb4 = new XSSFWorkbook(); ByteArrayOutputStream out4 = new ByteArrayOutputStream()) {
            Sheet s4 = wb4.createSheet();
            s4.createRow(0).createCell(0).setCellValue("Col0");
            Row r1 = s4.createRow(1);
            r1.createCell(0).setCellValue("EX01"); r1.createCell(1).setCellValue("Existing Email"); r1.createCell(2).setCellValue("existing@vju.ac.vn"); r1.createCell(3).setCellValue("STUDENT");
            Row r2 = s4.createRow(2);
            r2.createCell(0).setCellValue("EXISTING_CODE"); r2.createCell(1).setCellValue("Existing Code"); r2.createCell(2).setCellValue("new2@vju.ac.vn"); r2.createCell(3).setCellValue("STUDENT");
            Row r3 = s4.createRow(3);
            r3.createCell(0).setCellValue("NOCLS"); r3.createCell(1).setCellValue("No Class"); r3.createCell(2).setCellValue("nocls@vju.ac.vn"); r3.createCell(3).setCellValue("STUDENT");
            wb4.write(out4);
            legBytes = out4.toByteArray();
        }
        when(repository.findByEmail("existing@vju.ac.vn")).thenReturn(Optional.of(user));
        when(repository.findByUserCode("EXISTING_CODE")).thenReturn(Optional.of(user));
        Map<String, Object> legRes = service.importFromExcel(new MockMultipartFile("file", "leg.xlsx", "application/octet-stream", legBytes), true);
        assertTrue((Integer) legRes.get("invalidRows") >= 2);
    }

    @Test
    void signatureUpdateAndValidation() throws Exception {
        String validSig = ImageConversionUtils.generateSpecimenPngBase64("Nguyen Van A", "Sinh Vien", Color.BLUE);
        SignatureLog oldLog = new SignatureLog();
        oldLog.setSignatureImgUrl("DIGITALLY");
        when(repository.findById(10L)).thenReturn(Optional.of(user));
        when(signatureLogRepository.findBySignerId(10L)).thenReturn(List.of(oldLog));

        Map<String, Object> res = service.updateSignature(10L, validSig);
        assertNotNull(res.get("signatureHash"));
        assertEquals(false, res.get("isSignatureLocked"));
        verify(signatureLogRepository).save(oldLog);

        // BUS-AUTH03-04 (QA_05): User can update their own signature without being locked out
        assertNotNull(service.updateSignatureSpecimen(10L, validSig));
        assertFalse(Boolean.TRUE.equals(user.getIsSignatureLocked()));
        verify(emailService, atLeastOnce()).sendSignatureChangedEmail(eq(user), any());

        // QA_06: Backend rejects SVG, GIF, PDF, and arbitrary strings
        assertThrows(vn.edu.drl.backend.exception.BusinessException.class,
                () -> service.updateSignatureSpecimen(10L, "data:image/svg+xml;base64,PHN2Zz48L3N2Zz4="));
        assertThrows(vn.edu.drl.backend.exception.BusinessException.class,
                () -> service.updateSignatureSpecimen(10L, "not-an-image-string"));

        // Signature history + encrypted MinIO storage path (with admin unlock)
        vn.edu.drl.backend.dao.SignatureHistoryRepository mockHistRepo = mock(vn.edu.drl.backend.dao.SignatureHistoryRepository.class);
        vn.edu.drl.backend.service.interfaces.StorageService mockStorage = mock(vn.edu.drl.backend.service.interfaces.StorageService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "signatureHistoryRepository", mockHistRepo);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "storageService", mockStorage);
        user.setIsSignatureLocked(false);
        user.setSignatureUnlockedUntil(java.time.Instant.now().plus(7, java.time.temporal.ChronoUnit.DAYS));
        assertNotNull(service.updateSignatureSpecimen(10L, validSig));
        verify(mockHistRepo).save(any());
        verify(mockStorage).uploadBytes(any(byte[].class), eq("signatures"), eq("application/octet-stream"));
        when(mockHistRepo.findByUserIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());
        assertNotNull(service.getSignatureHistory(10L));

        // Keeping existing valid signature when null is passed (with admin unlock)
        user.setIsSignatureLocked(false);
        user.setSignatureUnlockedUntil(java.time.Instant.now().plus(7, java.time.temporal.ChronoUnit.DAYS));
        assertNotNull(service.updateSignatureSpecimen(10L, null));

        // Too small image throws ERR-013 (with admin unlock)
        user.setIsSignatureLocked(false);
        user.setSignatureUnlockedUntil(java.time.Instant.now().plus(7, java.time.temporal.ChronoUnit.DAYS));
        java.awt.image.BufferedImage tiny = new java.awt.image.BufferedImage(50, 20, java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.io.ByteArrayOutputStream tinyOut = new java.io.ByteArrayOutputStream();
        try {
            javax.imageio.ImageIO.write(tiny, "png", tinyOut);
        } catch (Exception ignored) {}
        String tinyB64 = "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(tinyOut.toByteArray());
        assertThrows(RuntimeException.class, () -> service.updateSignatureSpecimen(10L, tinyB64));

        // > 2MB signature throws ERR-012
        String hugeSig = "data:image/png;base64," + "A".repeat(3_000_000);
        assertThrows(RuntimeException.class, () -> service.updateSignatureSpecimen(10L, hugeSig));

        // Camunda runtimeService correlation path
        org.camunda.bpm.engine.RuntimeService mockCamunda = mock(org.camunda.bpm.engine.RuntimeService.class);
        org.camunda.bpm.engine.runtime.MessageCorrelationBuilder mcb = mock(org.camunda.bpm.engine.runtime.MessageCorrelationBuilder.class);
        when(mockCamunda.createMessageCorrelation("MSG_SIGNATURE_CHANGED")).thenReturn(mcb);
        when(mcb.processInstanceBusinessKey("sig-perm-10")).thenReturn(mcb);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "camundaRuntimeService", mockCamunda);
        user.setIsSignatureLocked(false);
        user.setSignatureUnlockedUntil(java.time.Instant.now().plus(7, java.time.temporal.ChronoUnit.DAYS));
        assertNotNull(service.updateSignatureSpecimen(10L, validSig));
        verify(mcb).correlateAll();

        assertThrows(RuntimeException.class, () -> service.validateSignatureNotDuplicate(10L, ""));
        assertDoesNotThrow(() -> service.validateSignatureNotDuplicate(10L, validSig));

        // grantSignatureChange with Camunda fallback to email
        org.springframework.test.util.ReflectionTestUtils.setField(service, "camundaRuntimeService", null);
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        UserResponse granted = service.grantSignatureChange(10L);
        assertFalse(granted.getIsSignatureLocked());
        verify(emailService).sendSignaturePermissionEmail(eq(user), any());

        // grantSignatureChange with active Camunda RuntimeService & existing active instance
        org.camunda.bpm.engine.RuntimeService mockCamunda2 = mock(org.camunda.bpm.engine.RuntimeService.class);
        org.camunda.bpm.engine.runtime.ProcessInstanceQuery piq = mock(org.camunda.bpm.engine.runtime.ProcessInstanceQuery.class);
        org.camunda.bpm.engine.runtime.ProcessInstance existingPi = mock(org.camunda.bpm.engine.runtime.ProcessInstance.class);
        when(existingPi.getId()).thenReturn("pi-1");
        when(mockCamunda2.createProcessInstanceQuery()).thenReturn(piq);
        when(piq.processDefinitionKey("signature-change-permission")).thenReturn(piq);
        when(piq.processInstanceBusinessKey("sig-perm-10")).thenReturn(piq);
        when(piq.active()).thenReturn(piq);
        when(piq.list()).thenReturn(List.of(existingPi));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "camundaRuntimeService", mockCamunda2);
        service.grantSignatureChange(10L);
        verify(mockCamunda2).deleteProcessInstance("pi-1", "Superseded by new admin grant");
        verify(mockCamunda2).startProcessInstanceByKey(eq("signature-change-permission"), eq("sig-perm-10"), anyMap());
    }
}
