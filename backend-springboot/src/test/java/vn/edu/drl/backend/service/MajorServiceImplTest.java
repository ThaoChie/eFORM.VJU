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
import vn.edu.drl.backend.dao.DepartmentRepository;
import vn.edu.drl.backend.dao.MajorRepository;
import vn.edu.drl.backend.dto.request.MajorRequest;
import vn.edu.drl.backend.exception.BusinessException;
import vn.edu.drl.backend.model.Department;
import vn.edu.drl.backend.model.Major;
import vn.edu.drl.backend.service.impl.MajorServiceImpl;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MajorServiceImplTest {

    @Mock
    private MajorRepository majorRepository;
    @Mock
    private DepartmentRepository departmentRepository;

    @InjectMocks
    private MajorServiceImpl service;

    @Test
    void crudOperations() {
        Department dept = new Department();
        dept.setId(1L);
        dept.setDeptCode("CNTT");
        dept.setDeptName("Khoa CNTT");

        Major m = new Major();
        m.setId(10L);
        m.setMajorCode("BCSE");
        m.setMajorName("CS");
        m.setDepartment(dept);
        m.setStatus(1);

        when(majorRepository.findAll(any(Sort.class))).thenReturn(List.of(m));
        assertEquals(1, service.findAll().size());

        when(majorRepository.findById(10L)).thenReturn(Optional.of(m));
        assertEquals("BCSE", service.findById(10L).getMajorCode());

        MajorRequest req = new MajorRequest();
        req.setMajorCode("BJS");
        req.setMajorName("Japan Studies");
        req.setDeptId(1L);
        when(majorRepository.existsByMajorCode("BJS")).thenReturn(false);
        when(departmentRepository.findById(1L)).thenReturn(Optional.of(dept));
        when(majorRepository.save(any(Major.class))).thenAnswer(inv -> inv.getArgument(0));
        assertEquals("BJS", service.create(req).getMajorCode());

        req.setMajorCode("");
        assertThrows(BusinessException.class, () -> service.create(req));

        req.setMajorName("Updated");
        req.setStatus(0);
        assertEquals(0, service.update(10L, req).getStatus());

        assertEquals(1, service.toggleStatus(10L).getStatus());
    }

    @Test
    void excelTemplateAndImport() throws Exception {
        assertTrue(service.generateExcelTemplate().length > 0);

        byte[] excelBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet();
            s.createRow(0).createCell(0).setCellValue("H");
            Row r1 = s.createRow(1);
            r1.createCell(0).setCellValue("BCSE");
            r1.createCell(1).setCellValue("CS");
            r1.createCell(2).setCellValue("CNTT");
            r1.createCell(3).setCellValue("1");
            Row r2 = s.createRow(2);
            r2.createCell(0).setCellValue(""); // invalid
            r2.createCell(1).setCellValue("Name");
            r2.createCell(2).setCellValue("CNTT");
            Row r3 = s.createRow(3);
            r3.createCell(0).setCellValue("M3");
            r3.createCell(1).setCellValue("Name3");
            r3.createCell(2).setCellValue("UNKNOWN_DEPT");
            wb.write(out);
            excelBytes = out.toByteArray();
        }

        Department dept = new Department();
        dept.setId(1L);
        dept.setDeptCode("CNTT");
        when(majorRepository.existsByMajorCode(anyString())).thenReturn(false);
        when(departmentRepository.findByDeptCode("CNTT")).thenReturn(Optional.of(dept));
        when(departmentRepository.findByDeptCode("UNKNOWN_DEPT")).thenReturn(Optional.empty());

        MockMultipartFile file = new MockMultipartFile("file", "majors.xlsx", "application/octet-stream", excelBytes);
        Map<String, Object> res = service.importFromExcel(file, false);
        assertEquals(1, res.get("validRows"));
        assertEquals(2, res.get("invalidRows"));
        verify(majorRepository).saveAll(anyList());
    }
}
