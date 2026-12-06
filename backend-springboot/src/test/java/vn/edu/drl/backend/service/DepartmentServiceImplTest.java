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
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.request.DepartmentRequest;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.exception.BusinessException;
import vn.edu.drl.backend.model.Department;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.impl.DepartmentServiceImpl;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DepartmentServiceImplTest {

    @Mock
    private DepartmentRepository repository;
    @Mock
    private ClassRepository classRepository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private DepartmentServiceImpl service;

    @Test
    void findAll_Create_Update_ToggleStatus() {
        Department d = new Department();
        d.setId(1L);
        d.setDeptCode("CNTT");
        d.setDeptName("Khoa CNTT");
        d.setStatus(1);

        User dean = new User();
        dean.setId(5L);
        dean.setFullName("Dean A");
        dean.setStatus(1);

        when(repository.findAll(any(Sort.class))).thenReturn(List.of(d));
        when(classRepository.countActiveByDepartmentId(1L)).thenReturn(2L);
        when(userRepository.countByDepartmentId(1L)).thenReturn(10L);
        when(userRepository.findByDepartmentIdAndRole(1L, Role.DEAN)).thenReturn(List.of(dean));

        var list = service.findAll();
        assertEquals(1, list.size());
        assertEquals("Dean A", list.get(0).getDeanName());

        DepartmentRequest req = new DepartmentRequest();
        req.setDeptCode("KT");
        req.setDeptName("Kinh te");
        when(repository.findByDeptCode("KT")).thenReturn(Optional.empty());
        when(repository.save(any(Department.class))).thenAnswer(inv -> inv.getArgument(0));
        assertEquals("KT", service.create(req).getDeptCode());

        when(repository.findByDeptCode("KT")).thenReturn(Optional.of(d));
        assertThrows(BusinessException.class, () -> service.create(req));

        when(repository.findById(1L)).thenReturn(Optional.of(d));
        req.setStatus(0);
        assertEquals(0, service.update(1L, req).getStatus());

        // Toggle when active with active classes -> throws
        d.setStatus(1);
        when(classRepository.countActiveByDepartmentId(1L)).thenReturn(1L);
        assertThrows(RuntimeException.class, () -> service.toggleStatus(1L));

        when(classRepository.countActiveByDepartmentId(1L)).thenReturn(0L);
        when(userRepository.countByDepartmentId(1L)).thenReturn(1L);
        assertThrows(RuntimeException.class, () -> service.toggleStatus(1L));

        when(userRepository.countByDepartmentId(1L)).thenReturn(0L);
        assertEquals(0, service.toggleStatus(1L).getStatus());
    }

    @Test
    void excelTemplateAndImport() throws Exception {
        byte[] tpl = service.generateExcelTemplate();
        assertTrue(tpl.length > 0);

        byte[] excelBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet();
            s.createRow(0).createCell(0).setCellValue("Header");
            Row r1 = s.createRow(1);
            r1.createCell(0).setCellValue("NEW_D");
            r1.createCell(1).setCellValue("New Dept");
            r1.createCell(2).setCellValue("1");
            Row r2 = s.createRow(2);
            r2.createCell(0).setCellValue(""); // missing code
            r2.createCell(1).setCellValue("No Code");
            Row r3 = s.createRow(3);
            r3.createCell(0).setCellValue("NEW_D"); // duplicate in file
            r3.createCell(1).setCellValue("Dup");
            wb.write(out);
            excelBytes = out.toByteArray();
        }

        when(repository.findByDeptCode("NEW_D")).thenReturn(Optional.empty());
        MockMultipartFile file = new MockMultipartFile("file", "dept.xlsx", "application/octet-stream", excelBytes);
        Map<String, Object> res = service.importFromExcel(file, false);
        assertEquals(1, res.get("validRows"));
        assertEquals(2, res.get("invalidRows"));
        verify(repository).saveAll(anyList());
    }
}
