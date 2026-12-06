package vn.edu.drl.backend.service;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.drl.backend.dao.ClassRepository;
import vn.edu.drl.backend.dao.DepartmentRepository;
import vn.edu.drl.backend.dao.MajorRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.request.ClassRequest;
import vn.edu.drl.backend.dto.response.ClassResponse;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.exception.BusinessException;
import vn.edu.drl.backend.model.ClassEntity;
import vn.edu.drl.backend.model.Department;
import vn.edu.drl.backend.model.Major;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.impl.ClassServiceImpl;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClassServiceImplTest {

    @Mock private ClassRepository repository;
    @Mock private DepartmentRepository deptRepo;
    @Mock private MajorRepository majorRepo;
    @Mock private UserRepository userRepo;

    @InjectMocks
    private ClassServiceImpl service;

    @Test
    void crudAndToggleStatus() {
        Department dept = new Department();
        dept.setId(1L);
        dept.setDeptCode("CNTT");
        dept.setDeptName("Khoa CNTT");

        Major major = new Major();
        major.setId(2L);
        major.setMajorCode("BCSE");
        major.setMajorName("CS");
        major.setDepartment(dept);

        ClassEntity cls = new ClassEntity();
        cls.setId(10L);
        cls.setClassCode("IT01");
        cls.setClassName("IT 01");
        cls.setAcademicCohort("2023-2027");
        cls.setStatus(1);
        cls.setMajor(major);
        cls.setDepartment(dept);

        User dean = new User();
        dean.setId(5L);
        dean.setFullName("Dean");

        User leader = new User();
        leader.setId(6L);
        leader.setUserCode("SV01");
        leader.setFullName("Leader");

        when(repository.findAll(any(Sort.class))).thenReturn(List.of(cls));
        when(userRepo.findFirstByDepartmentIdAndRole(1L, Role.DEAN)).thenReturn(Optional.of(dean));
        when(userRepo.countByClassEntityId(10L)).thenReturn(0L);
        when(userRepo.findByClassEntityIdAndRole(10L, Role.CLASS_LEADER)).thenReturn(List.of(leader));
        when(userRepo.findByClassEntityIdAndRole(10L, Role.CLASS_DEPUTY)).thenReturn(List.of());

        List<ClassResponse> all = service.findAll();
        assertEquals(1, all.size());
        assertEquals("Dean", all.get(0).getDeanName());

        ClassRequest req = new ClassRequest();
        req.setClassCode("IT02");
        req.setClassName("IT 02");
        req.setMajorId(2L);
        req.setLeaderIds(List.of(6L));
        req.setDeputyIds(List.of());
        when(repository.findByClassCode("IT02")).thenReturn(Optional.empty());
        when(majorRepo.findById(2L)).thenReturn(Optional.of(major));
        when(repository.save(any(ClassEntity.class))).thenAnswer(inv -> {
            ClassEntity c = inv.getArgument(0);
            c.setId(11L);
            return c;
        });
        when(userRepo.findById(6L)).thenReturn(Optional.of(leader));

        assertEquals("IT02", service.create(req).getClassCode());

        when(repository.findById(10L)).thenReturn(Optional.of(cls));
        req.setClassName("Updated");
        req.setMajorId(null);
        req.setDeptId(1L);
        when(deptRepo.findById(1L)).thenReturn(Optional.of(dept));
        when(userRepo.findByClassEntityIdAndRole(anyLong(), eq(Role.CLASS_LEADER))).thenReturn(List.of(leader));
        User oldDeputy = new User(); oldDeputy.setId(99L);
        when(userRepo.findByClassEntityIdAndRole(anyLong(), eq(Role.CLASS_DEPUTY))).thenReturn(List.of(oldDeputy));
        req.setLeaderIds(List.of());
        req.setDeputyIds(List.of(6L));
        assertEquals("Updated", service.update(10L, req).getClassName());

        cls.setStatus(1);
        when(userRepo.countByClassEntityId(anyLong())).thenReturn(5L);
        assertThrows(BusinessException.class, () -> service.toggleStatus(10L));

        when(userRepo.countByClassEntityId(anyLong())).thenReturn(0L);
        assertEquals(0, service.toggleStatus(10L).getStatus());
    }

    @Test
    void excelTemplateAndImport() throws Exception {
        assertTrue(service.generateExcelTemplate().length > 0);

        byte[] excelBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet();
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("Mã lớp *");
            h.createCell(1).setCellValue("Tên lớp *");
            h.createCell(2).setCellValue("Mã Ngành *");
            h.createCell(3).setCellValue("Niên khóa");
            h.createCell(4).setCellValue("Mã Lớp trưởng");
            h.createCell(5).setCellValue("Mã Lớp phó");
            h.createCell(6).setCellValue("Trạng thái");

            Row r1 = s.createRow(1);
            r1.createCell(0).setCellValue("IT99");
            r1.createCell(1).setCellValue("IT 99");
            r1.createCell(2).setCellValue("BCSE");
            r1.createCell(3).setCellValue("2026");
            r1.createCell(4).setCellValue("SV01");
            r1.createCell(5).setCellValue("SV02");
            r1.createCell(6).setCellValue("1");

            Row r2 = s.createRow(2);
            r2.createCell(0).setCellValue("");
            r2.createCell(1).setCellValue("Invalid");

            Row r3 = s.createRow(3);
            r3.createCell(0).setCellValue("IT98");
            r3.createCell(1).setCellValue("IT 98");
            r3.createCell(2).setCellValue("UNKNOWN");

            Row r4 = s.createRow(4);
            r4.createCell(0).setCellValue("IT99"); // duplicate in file
            r4.createCell(1).setCellValue("Dup");
            r4.createCell(2).setCellValue("BCSE");

            Row r5 = s.createRow(5);
            r5.createCell(0).setCellValue("IT97");
            r5.createCell(1).setCellValue("Conflict Officer");
            r5.createCell(2).setCellValue("BCSE");
            r5.createCell(4).setCellValue("SV01");
            r5.createCell(5).setCellValue("SV01"); // same user as leader & deputy

            wb.write(out);
            excelBytes = out.toByteArray();
        }

        Major major = new Major();
        major.setMajorCode("BCSE");
        User u1 = new User();
        u1.setUserCode("SV01");
        User u2 = new User();
        u2.setUserCode("SV02");

        when(repository.findByClassCode(anyString())).thenReturn(Optional.empty());
        when(majorRepo.findByMajorCode("BCSE")).thenReturn(Optional.of(major));
        lenient().when(majorRepo.findByMajorCode("UNKNOWN")).thenReturn(Optional.empty());
        when(deptRepo.findByDeptCode(anyString())).thenReturn(Optional.empty());
        lenient().when(userRepo.findByUserCode("SV01")).thenReturn(Optional.of(u1));
        lenient().when(userRepo.findByUserCode("SV02")).thenReturn(Optional.of(u2));
        when(repository.save(any(ClassEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        MockMultipartFile file = new MockMultipartFile("file", "classes.xlsx", "application/octet-stream", excelBytes);
        Map<String, Object> res = service.importFromExcel(file, false);
        assertTrue((Integer) res.get("validRows") >= 1);
        assertTrue((Integer) res.get("invalidRows") >= 3);

        // Empty excel returns early
        byte[] emptyBytes;
        try (XSSFWorkbook wb2 = new XSSFWorkbook(); ByteArrayOutputStream out2 = new ByteArrayOutputStream()) {
            wb2.createSheet().createRow(0).createCell(0).setCellValue("Only Header");
            wb2.write(out2);
            emptyBytes = out2.toByteArray();
        }
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.xlsx", "application/octet-stream", emptyBytes);
        assertEquals(0, service.importFromExcel(emptyFile, true).get("validRows"));

        User oldLeader = new User(); oldLeader.setRole(Role.CLASS_LEADER);
        when(userRepo.findByClassEntityId(any())).thenReturn(List.of(oldLeader));
        when(userRepo.findByUserCode("MISSING_SV")).thenReturn(Optional.empty());

        // Positional headers (non-dynamic) + deptId create + missing leader error
        byte[] posBytes;
        try (XSSFWorkbook wb3 = new XSSFWorkbook(); ByteArrayOutputStream out3 = new ByteArrayOutputStream()) {
            Sheet s3 = wb3.createSheet();
            s3.createRow(0).createCell(0).setCellValue("Col0");
            Row r = s3.createRow(1);
            r.createCell(0).setCellValue("IT50");
            r.createCell(1).setCellValue("IT 50");
            r.createCell(2).setCellValue("BCSE");
            r.createCell(3).setCellValue("2026");
            r.createCell(4).setCellValue("SV01");
            r.createCell(5).setCellValue("SV02");
            Row rBadLeader = s3.createRow(2);
            rBadLeader.createCell(0).setCellValue("IT52");
            rBadLeader.createCell(1).setCellValue("IT 52");
            rBadLeader.createCell(2).setCellValue("BCSE");
            rBadLeader.createCell(4).setCellValue("MISSING_SV");
            wb3.write(out3);
            posBytes = out3.toByteArray();
        }
        MockMultipartFile posFile = new MockMultipartFile("file", "pos.xlsx", "application/octet-stream", posBytes);
        Map<String, Object> posRes = service.importFromExcel(posFile, false);
        assertEquals(1, posRes.get("validRows"));
        assertEquals(1, posRes.get("invalidRows"));

        ClassRequest deptReq = new ClassRequest();
        deptReq.setClassCode("IT51");
        deptReq.setClassName("IT 51");
        deptReq.setDeptId(1L);
        when(deptRepo.findById(1L)).thenReturn(Optional.of(new Department()));
        assertEquals("IT51", service.create(deptReq).getClassCode());
    }
}
