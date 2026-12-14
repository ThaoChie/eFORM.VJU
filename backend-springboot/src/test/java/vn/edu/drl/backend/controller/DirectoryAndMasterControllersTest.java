package vn.edu.drl.backend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.drl.backend.dto.response.*;
import vn.edu.drl.backend.model.Department;
import vn.edu.drl.backend.security.JwtUtil;
import vn.edu.drl.backend.service.interfaces.*;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({
        DepartmentController.class,
        MajorController.class,
        ClassController.class,
        OfficeController.class,
        SemesterController.class,
        CriteriaController.class,
        FormVersionController.class
})
class DirectoryAndMasterControllersTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private JwtUtil jwtUtil;
    @MockBean private DepartmentService departmentService;
    @MockBean private MajorService majorService;
    @MockBean private ClassService classService;
    @MockBean private OfficeService officeService;
    @MockBean private SemesterService semesterService;
    @MockBean private CriteriaService criteriaService;
    @MockBean private FormVersionService formVersionService;

    @Test
    @WithMockUser(authorities = "ADMIN")
    void departmentEndpoints() throws Exception {
        when(departmentService.findAll()).thenReturn(List.of());
        when(departmentService.create(any())).thenReturn(new Department());
        when(departmentService.update(eq(1L), any())).thenReturn(new Department());
        when(departmentService.generateExcelTemplate()).thenReturn("xlsx".getBytes());
        when(departmentService.importFromExcel(any(), eq(false))).thenReturn(Map.of("validRows", 1));
        when(departmentService.toggleStatus(1L)).thenReturn(new Department());

        mockMvc.perform(get("/api/v1/departments")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/departments").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"deptCode\":\"IT\",\"deptName\":\"IT\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/departments/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"deptCode\":\"IT\",\"deptName\":\"IT\"}")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/departments/template-excel")).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/departments/import").file(new MockMultipartFile("file", "d.xlsx", "application/octet-stream", "x".getBytes())).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/departments/1/toggle-status").with(csrf())).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void majorEndpoints() throws Exception {
        when(majorService.findAll()).thenReturn(List.of());
        when(majorService.findById(1L)).thenReturn(new MajorResponse());
        when(majorService.create(any())).thenReturn(new MajorResponse());
        when(majorService.update(eq(1L), any())).thenReturn(new MajorResponse());
        when(majorService.generateExcelTemplate()).thenReturn("xlsx".getBytes());
        when(majorService.importFromExcel(any(), eq(false))).thenReturn(Map.of("validRows", 1));
        when(majorService.toggleStatus(1L)).thenReturn(new MajorResponse());

        mockMvc.perform(get("/api/v1/majors")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/majors/1")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/majors").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"majorCode\":\"CS\",\"majorName\":\"CS\",\"deptId\":1}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/majors/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"majorCode\":\"CS\",\"majorName\":\"CS\",\"deptId\":1}")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/majors/template-excel")).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/majors/import").file(new MockMultipartFile("file", "m.xlsx", "application/octet-stream", "x".getBytes())).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/majors/1/toggle-status").with(csrf())).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void classAndOfficeEndpoints() throws Exception {
        when(classService.findAll()).thenReturn(List.of());
        when(classService.create(any())).thenReturn(new ClassResponse());
        when(classService.update(eq(1L), any())).thenReturn(new ClassResponse());
        when(classService.toggleStatus(1L)).thenReturn(new ClassResponse());
        when(classService.generateExcelTemplate()).thenReturn("xlsx".getBytes());
        when(classService.importFromExcel(any(), eq(false))).thenReturn(Map.of("validRows", 1));

        mockMvc.perform(get("/api/v1/classes")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/classes").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"classCode\":\"IT1\",\"className\":\"IT1\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/classes/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"classCode\":\"IT1\",\"className\":\"IT1\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/classes/1/toggle-status").with(csrf())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/classes/template-excel")).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/classes/import").file(new MockMultipartFile("file", "c.xlsx", "application/octet-stream", "x".getBytes())).with(csrf())).andExpect(status().isOk());

        when(officeService.findAll()).thenReturn(List.of());
        OfficeResponse officeResp = new OfficeResponse(new vn.edu.drl.backend.model.Office(), "Head", 1L);
        when(officeService.create(any())).thenReturn(officeResp);
        when(officeService.update(eq(1L), any())).thenReturn(officeResp);
        when(officeService.toggleStatus(1L)).thenReturn(Map.of("status", 0));
        when(officeService.generateExcelTemplate()).thenReturn("xlsx".getBytes());
        when(officeService.exportToExcel()).thenReturn("xlsx".getBytes());
        when(officeService.importFromExcel(any(), eq(false))).thenReturn(Map.of("validRows", 1));

        mockMvc.perform(get("/api/v1/offices")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/offices").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"officeCode\":\"O1\",\"officeName\":\"O1\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/offices/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"officeCode\":\"O1\",\"officeName\":\"O1\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/offices/1/toggle-status").with(csrf())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/offices/template-excel")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/offices/export")).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/offices/import").file(new MockMultipartFile("file", "o.xlsx", "application/octet-stream", "x".getBytes())).with(csrf())).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(authorities = "ADMIN")
    void semesterCriteriaAndFormVersionEndpoints() throws Exception {
        when(semesterService.getAllSemesters()).thenReturn(List.of());
        when(semesterService.getSemesterById(1L)).thenReturn(new SemesterResponse());
        when(semesterService.createSemester(any())).thenReturn(new SemesterResponse());
        when(semesterService.updateSemester(eq(1L), any())).thenReturn(new SemesterResponse());

        mockMvc.perform(get("/api/v1/semesters")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/semesters/1")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/semesters").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"semesterCode\":\"HK1\",\"semesterName\":\"HK1\",\"academicYear\":\"2026-2027\",\"startDate\":\"2026-09-01\",\"endDate\":\"2026-12-31\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/semesters/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"semesterCode\":\"HK1\",\"semesterName\":\"HK1\",\"academicYear\":\"2026-2027\",\"startDate\":\"2026-09-01\",\"endDate\":\"2026-12-31\"}")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/semesters/1").with(csrf())).andExpect(status().isOk());

        when(criteriaService.getCriteriaBySemester(1L)).thenReturn(List.of());
        when(criteriaService.getCriteriaById(1L)).thenReturn(new CriteriaResponse());
        when(criteriaService.createCriteria(any())).thenReturn(new CriteriaResponse());
        when(criteriaService.updateCriteria(eq(1L), any())).thenReturn(new CriteriaResponse());

        mockMvc.perform(get("/api/v1/criteria").param("semesterId", "1")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/criteria/1")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/criteria").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"semesterId\":1,\"fieldId\":1,\"criteriaCode\":\"C1\",\"title\":\"T\",\"maxScore\":10}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/criteria/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"semesterId\":1,\"fieldId\":1,\"criteriaCode\":\"C1\",\"title\":\"T\",\"maxScore\":10}")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/criteria/1").with(csrf())).andExpect(status().isOk());

        when(formVersionService.getTemplates()).thenReturn(List.of());
        when(formVersionService.getTemplateById(1L)).thenReturn(new FormVersionResponse());
        when(formVersionService.getTemplateVersions(1L)).thenReturn(List.of());
        when(formVersionService.checkDeactivate(1L)).thenReturn(Map.of("canDeactivate", true));
        when(formVersionService.createTemplate(any())).thenReturn(new FormVersionResponse());
        when(formVersionService.updateTemplate(eq(1L), any())).thenReturn(new FormVersionResponse());
        when(formVersionService.activateTemplate(eq(1L), any())).thenReturn(new FormVersionResponse());
        when(formVersionService.deactivateTemplate(eq(1L), any())).thenReturn(new FormVersionResponse());

        mockMvc.perform(get("/api/v1/forms/templates")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/forms/templates/1")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/forms/templates/1/versions")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/forms/templates/1/check-deactivate")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/forms/templates").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"formCode\":\"DRL\",\"formName\":\"DRL\",\"semesterId\":1}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/forms/templates/1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"formCode\":\"DRL\",\"formName\":\"DRL\",\"semesterId\":1}")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/forms/templates/1/activate").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"ok\"}")).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/forms/templates/1/deactivate").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"no\"}")).andExpect(status().isOk());
    }
}
