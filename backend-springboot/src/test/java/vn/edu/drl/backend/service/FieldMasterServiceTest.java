package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.drl.backend.dao.CriteriaRepository;
import vn.edu.drl.backend.dao.FieldMasterHistoryRepository;
import vn.edu.drl.backend.dao.FieldMasterRepository;
import vn.edu.drl.backend.dto.request.FieldMasterRequest;
import vn.edu.drl.backend.dto.response.FieldMasterResponse;
import vn.edu.drl.backend.enu.FieldDataType;
import vn.edu.drl.backend.model.FieldMaster;
import vn.edu.drl.backend.model.FieldMasterHistory;
import vn.edu.drl.backend.service.impl.FieldMasterServiceImpl;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FieldMasterServiceTest {

    @Mock
    private FieldMasterRepository fieldMasterRepository;

    @Mock
    private CriteriaRepository criteriaRepository;

    @Mock
    private FieldMasterHistoryRepository fieldMasterHistoryRepository;

    @InjectMocks
    private FieldMasterServiceImpl fieldMasterService;

    private FieldMasterRequest validRequest;
    private FieldMaster mockField;

    @BeforeEach
    void setUp() {
        validRequest = new FieldMasterRequest();
        validRequest.setFieldCode("test_field");
        validRequest.setFieldName("Test Field");
        validRequest.setDataType(FieldDataType.NUMBER);
        validRequest.setMinValue(new BigDecimal("0"));
        validRequest.setMaxValue(new BigDecimal("100"));

        mockField = new FieldMaster();
        mockField.setId(1L);
        mockField.setFieldCode("test_field");
        mockField.setFieldName("Test Field");
        mockField.setDataType(FieldDataType.NUMBER);
        mockField.setIsActive(true);
        mockField.setVersion("1.0");
    }

    @Test
    void createField_Success() {
        when(fieldMasterRepository.existsByFieldCode("test_field")).thenReturn(false);
        when(fieldMasterRepository.save(any(FieldMaster.class))).thenAnswer(inv -> {
            FieldMaster f = inv.getArgument(0);
            f.setId(1L);
            return f;
        });

        FieldMasterResponse response = fieldMasterService.createField(validRequest);

        assertNotNull(response);
        assertEquals("test_field", response.getFieldCode());
        assertEquals("1.0", response.getVersion());
        verify(fieldMasterRepository, times(1)).save(any(FieldMaster.class));
        verify(fieldMasterHistoryRepository, times(1)).save(any(FieldMasterHistory.class));
    }

    @Test
    void createField_DuplicateFieldCode_ThrowsException() {
        when(fieldMasterRepository.existsByFieldCode("test_field")).thenReturn(true);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> fieldMasterService.createField(validRequest));
        assertEquals("DUPLICATE: field_code exists", ex.getMessage());
    }

    @Test
    void createField_InvalidMinMax_ThrowsException() {
        validRequest.setMinValue(new BigDecimal("100"));
        validRequest.setMaxValue(new BigDecimal("0"));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> fieldMasterService.createField(validRequest));
        assertEquals("VALIDATION_ERROR: min_value must be <= max_value", ex.getMessage());
    }

    @Test
    void createField_InvalidRegex_ThrowsException() {
        validRequest.setRegexPattern("[A-Z"); // Invalid Regex

        RuntimeException ex = assertThrows(RuntimeException.class, () -> fieldMasterService.createField(validRequest));
        assertEquals("VALIDATION_ERROR: Invalid regex pattern", ex.getMessage());
    }

    @Test
    void updateField_Success_IncrementsVersion() {
        when(fieldMasterRepository.findById(1L)).thenReturn(Optional.of(mockField));
        when(fieldMasterRepository.save(any(FieldMaster.class))).thenAnswer(inv -> inv.getArgument(0));

        FieldMasterResponse response = fieldMasterService.updateField(1L, validRequest);

        assertNotNull(response);
        assertEquals("1.1", response.getVersion());
        assertNotNull(response.getUpdatedAt());
        verify(fieldMasterRepository, times(1)).save(any(FieldMaster.class));
        verify(fieldMasterHistoryRepository, atLeastOnce()).save(any(FieldMasterHistory.class));
    }

    @Test
    void updateField_ChangeFieldCodeLocked_ThrowsException() {
        FieldMasterRequest newRequest = new FieldMasterRequest();
        newRequest.setFieldCode("new_code");
        newRequest.setDataType(FieldDataType.STRING);

        when(fieldMasterRepository.findById(1L)).thenReturn(Optional.of(mockField));
        when(criteriaRepository.existsByFieldMasterId(1L)).thenReturn(true);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> fieldMasterService.updateField(1L, newRequest));
        assertEquals("FORM_LOCKED_FIELD_CODE", ex.getMessage());
    }

    @Test
    void toggleStatus_Success() {
        when(fieldMasterRepository.findById(1L)).thenReturn(Optional.of(mockField));
        when(fieldMasterRepository.save(any(FieldMaster.class))).thenAnswer(invocation -> invocation.getArgument(0));

        FieldMasterResponse response = fieldMasterService.toggleStatus(1L);

        assertFalse(response.getIsActive()); // Original was true, should be toggled to false
        verify(fieldMasterRepository, times(1)).save(any(FieldMaster.class));
        verify(fieldMasterHistoryRepository, atLeastOnce()).save(any(FieldMasterHistory.class));
    }

    @Test
    void getFieldById_Success() {
        when(fieldMasterRepository.findById(1L)).thenReturn(Optional.of(mockField));

        FieldMasterResponse response = fieldMasterService.getFieldById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals("1.0", response.getVersion());
    }

    @Test
    void getAllFields_History_Template_And_Import() throws Exception {
        when(fieldMasterRepository.findAll(any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(java.util.List.of(mockField)));
        assertEquals(1, fieldMasterService.getAllFields(org.springframework.data.domain.PageRequest.of(0, 10)).getTotalElements());

        FieldMasterHistory h = new FieldMasterHistory();
        h.setId(1L);
        h.setFieldId(1L);
        h.setVersion("1.0");
        when(fieldMasterHistoryRepository.findByFieldIdOrderByIdDesc(1L)).thenReturn(java.util.List.of(h));
        assertEquals(1, fieldMasterService.getFieldHistories(1L).size());

        assertEquals("1.1", FieldMasterServiceImpl.incrementVersion(null));
        assertEquals("2.1", FieldMasterServiceImpl.incrementVersion("v2"));
        assertEquals("1.1", FieldMasterServiceImpl.incrementVersion("abc"));

        assertTrue(fieldMasterService.generateExcelTemplate().length > 0);

        byte[] excelBytes;
        try (org.apache.poi.xssf.usermodel.XSSFWorkbook wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            var s = wb.createSheet();
            s.createRow(0).createCell(0).setCellValue("H");
            var r1 = s.createRow(1);
            r1.createCell(0).setCellValue("VALID_CODE_1");
            r1.createCell(1).setCellValue("Valid Field");
            r1.createCell(2).setCellValue("TEXT");
            r1.createCell(3).setCellValue("COMMON");
            r1.createCell(4).setCellValue("1");
            r1.createCell(5).setCellValue("0");
            r1.createCell(6).setCellValue("10");
            r1.createCell(7).setCellValue("^[a-z]+$");
            r1.createCell(8).setCellValue("desc");
            r1.createCell(9).setCellValue("1");

            var r2 = s.createRow(2);
            r2.createCell(0).setCellValue("bad-code!");
            r2.createCell(1).setCellValue("Bad");
            r2.createCell(2).setCellValue("STRING");

            var r3 = s.createRow(3);
            r3.createCell(0).setCellValue("CODE_3");
            r3.createCell(1).setCellValue("Bad Type");
            r3.createCell(2).setCellValue("UNKNOWN_TYPE");

            var r4 = s.createRow(4);
            r4.createCell(0).setCellValue("CODE_4");
            r4.createCell(1).setCellValue("Bad MinMax");
            r4.createCell(2).setCellValue("SO");
            r4.createCell(5).setCellValue("20");
            r4.createCell(6).setCellValue("10");

            wb.write(out);
            excelBytes = out.toByteArray();
        }

        when(fieldMasterRepository.existsByFieldCode(anyString())).thenReturn(false);
        lenient().when(fieldMasterRepository.save(any(FieldMaster.class))).thenAnswer(inv -> inv.getArgument(0));
        var file = new org.springframework.mock.web.MockMultipartFile("file", "fields.xlsx", "application/octet-stream", excelBytes);
        var res = fieldMasterService.importFromExcel(file, false);
        assertEquals(1, res.get("validRows"));
        assertEquals(3, res.get("invalidRows"));
        // VAL-ADM06-03: Block entire file when any row has error
        verify(fieldMasterRepository, never()).save(any(FieldMaster.class));
    }
}
