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
import vn.edu.drl.backend.dao.OfficeRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.request.OfficeRequest;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.model.Office;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.impl.OfficeServiceImpl;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OfficeServiceImplTest {

    @Mock
    private OfficeRepository repository;
    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private OfficeServiceImpl service;

    @Test
    void crudAndExportOperations() {
        Office o = new Office();
        o.setId(1L);
        o.setOfficeCode("PDT");
        o.setOfficeName("Phong Dao Tao");
        o.setStatus(1);

        User head = new User();
        head.setId(5L);
        head.setFullName("Admin Head");
        head.setRole(Role.ADMIN);
        head.setPositionTitle("PDT");

        when(repository.findAll(any(Sort.class))).thenReturn(List.of(o));
        when(userRepository.findAll()).thenReturn(List.of(head));
        assertEquals(1, service.findAll().size());
        assertTrue(service.exportToExcel().length > 0);
        assertTrue(service.generateExcelTemplate().length > 0);

        OfficeRequest req = new OfficeRequest();
        req.setOfficeCode("CTSV");
        req.setOfficeName("Cong tac SV");
        req.setHeadId(5L);
        when(repository.findByOfficeCode("CTSV")).thenReturn(Optional.empty());
        when(userRepository.findById(5L)).thenReturn(Optional.of(head));
        assertEquals("CTSV", service.create(req).getOfficeCode());

        when(repository.findById(1L)).thenReturn(Optional.of(o));
        req.setOfficeName("Updated");
        req.setStatus(0);
        assertEquals("Updated", service.update(1L, req).getOfficeName());

        o.setStatus(1);
        head.setIsActive(true);
        assertThrows(RuntimeException.class, () -> service.toggleStatus(1L));

        head.setIsActive(false);
        when(repository.save(any(Office.class))).thenAnswer(inv -> inv.getArgument(0));
        Office toggled = (Office) service.toggleStatus(1L);
        assertEquals(0, toggled.getStatus());
    }

    @Test
    void importFromExcel_ValidAndInvalidRows() throws Exception {
        byte[] excelBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet();
            s.createRow(0).createCell(0).setCellValue("H");
            Row r1 = s.createRow(1);
            r1.createCell(0).setCellValue("PB01");
            r1.createCell(1).setCellValue("Office 1");
            r1.createCell(2).setCellValue("admin01");
            r1.createCell(3).setCellValue("1");
            Row r2 = s.createRow(2);
            r2.createCell(0).setCellValue("");
            r2.createCell(1).setCellValue("No Code");
            wb.write(out);
            excelBytes = out.toByteArray();
        }

        User head = new User();
        head.setUserCode("admin01");
        when(repository.findByOfficeCode("PB01")).thenReturn(Optional.empty());
        when(userRepository.findByUserCode("admin01")).thenReturn(Optional.of(head));

        MockMultipartFile file = new MockMultipartFile("file", "office.xlsx", "application/octet-stream", excelBytes);
        Map<String, Object> res = service.importFromExcel(file, false);
        assertEquals(1, res.get("validRows"));
        assertEquals(1, res.get("invalidRows"));
        verify(repository).saveAll(anyList());
    }
}
