package vn.edu.drl.backend.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.edu.drl.backend.dto.response.*;
import vn.edu.drl.backend.dto.response.dashboard.*;
import vn.edu.drl.backend.enu.EvaluationPeriodStatus;
import vn.edu.drl.backend.security.JwtUtil;
import vn.edu.drl.backend.service.interfaces.*;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({
        AuthController.class,
        UserController.class,
        EditorController.class,
        WorkflowController.class,
        EvaluationPeriodController.class,
        AdminApprovalController.class,
        DashboardController.class,
        NotificationController.class,
        PublicVerifyController.class,
        ReportController.class
})
class WorkflowAndCoreControllersTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private JwtUtil jwtUtil;
    @MockBean private AuthService authService;
    @MockBean private UserService userService;
    @MockBean private EditorService editorService;
    @MockBean private StorageService storageService;
    @MockBean private WorkflowService workflowService;
    @MockBean private EvaluationPeriodService evaluationPeriodService;
    @MockBean private AdminApprovalService adminApprovalService;
    @MockBean private DashboardService dashboardService;
    @MockBean private NotificationService notificationService;
    @MockBean private PublicVerifyService publicVerifyService;
    @MockBean private ReportService reportService;

    private static RequestPostProcessor authRole(String role) {
        return authentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority(role), new SimpleGrantedAuthority("ROLE_" + role))));
    }

    @Test
    void authEndpoints() throws Exception {
        when(authService.login(any())).thenReturn(new AuthResponse("tok", "STUDENT", false, false));
        when(authService.me(1L)).thenReturn(AuthUserResponse.builder().id(1L).email("a@vju.ac.vn").build());

        mockMvc.perform(post("/api/v1/auth/login").with(authRole("STUDENT")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"a@vju.ac.vn\",\"password\":\"123\"}")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me").with(authRole("STUDENT"))).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/auth/change-password").with(authRole("STUDENT")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"oldPassword\":\"a\",\"newPassword\":\"Abcd1234\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/forgot-password").with(authRole("STUDENT")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"a@vju.ac.vn\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/verify-reset-otp").with(authRole("STUDENT")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"a@vju.ac.vn\",\"otp\":\"123456\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/auth/reset-password").with(authRole("STUDENT")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"t\",\"newPassword\":\"Abcd1234\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/auth/notification-preferences").with(authRole("STUDENT")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"emailRemindersEnabled\":true}")).andExpect(status().isOk());
    }

    @Test
    void userEndpoints() throws Exception {
        when(userService.findUsers(any(), any(), any(), any())).thenReturn(List.of());
        when(userService.create(any())).thenReturn(new UserResponse());
        when(userService.update(eq(1L), any())).thenReturn(new UserResponse());
        when(userService.toggleStatus(1L)).thenReturn(new UserResponse());
        when(userService.grantSignatureChange(1L)).thenReturn(new UserResponse());
        when(userService.generateExcelTemplate()).thenReturn("xlsx".getBytes());
        when(userService.importFromExcel(any(), eq(false))).thenReturn(Map.of("validRows", 1));
        when(userService.exportToExcel(any(), any(), any(), any())).thenReturn("xlsx".getBytes());
        when(userService.updateSignature(eq(1L), any())).thenReturn(Map.of("signatureHash", "h"));

        mockMvc.perform(get("/api/v1/users").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/users").with(authRole("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"u@vju.ac.vn\",\"fullName\":\"U\",\"role\":\"STUDENT\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/users/1").with(authRole("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"u@vju.ac.vn\",\"fullName\":\"U\",\"role\":\"STUDENT\"}")).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/users/1/toggle-status").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/users/1/grant-signature-change").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/users/template-excel").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/users/import").file(new MockMultipartFile("file", "u.xlsx", "application/octet-stream", "x".getBytes())).with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/users/export").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/users/signature").with(authRole("STUDENT")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"signatureBase64\":\"data:image/png;base64,AAA\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/users/signature/check").with(authRole("STUDENT")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"signatureBase64\":\"data:image/png;base64,AAA\"}")).andExpect(status().isOk());
    }

    @Test
    void editorAndWorkflowEndpoints() throws Exception {
        when(editorService.getMyForm(1L, 1L)).thenReturn(new EditorFormResponse());
        when(editorService.getMyFormById(1L, 10L)).thenReturn(new EditorFormResponse());
        when(editorService.getMyHistory(1L)).thenReturn(List.of());
        when(editorService.uploadProof(eq(1L), eq(1L), any())).thenReturn("proof.png");
        when(editorService.getProofBytes(1L, "proof.png")).thenReturn("png".getBytes());

        mockMvc.perform(get("/api/v1/editor/my-form").param("semesterId", "1").with(authRole("STUDENT"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/editor/form/10").with(authRole("STUDENT"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/editor/history").with(authRole("STUDENT"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/editor/save-draft").with(authRole("STUDENT")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"semesterId\":1}")).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/editor/upload-proof").file(new MockMultipartFile("file", "p.png", "image/png", "x".getBytes())).param("semesterId", "1").with(authRole("STUDENT")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/editor/proofs/proof.png").with(authRole("STUDENT"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/editor/submit-and-sign").with(authRole("STUDENT")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"semesterId\":1,\"signatureBase64\":\"sig\"}")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/editor/cancel-draft").param("semesterId", "1").with(authRole("STUDENT")).with(csrf())).andExpect(status().isOk());

        when(workflowService.getPendingQueue(eq(1L), any())).thenReturn(new PageImpl<>(List.of()));
        when(workflowService.getFormDetail(1L, 10L)).thenReturn(new WorkflowDetailResponse());
        when(workflowService.getDeanBatches(1L)).thenReturn(List.of());
        when(workflowService.deanApproveBatch(eq(1L), any(), anyString())).thenReturn(new DeanApproveBatchResponse());
        when(workflowService.getBatchForms(eq(1L), anyString(), any())).thenReturn(List.of());
        when(workflowService.triggerClassLeaderReminders()).thenReturn(Map.of("sentCount", 1));
        when(workflowService.triggerDeanReminders()).thenReturn(Map.of("sentCount", 1));

        mockMvc.perform(get("/api/v1/workflow/pending-queue").with(authRole("CLASS_LEADER"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workflow/forms/10").with(authRole("CLASS_LEADER"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workflow/10/class/draft").with(authRole("CLASS_LEADER")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workflow/10/class/approve").with(authRole("CLASS_LEADER")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workflow/dean/batches").with(authRole("DEAN"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workflow/10/reject").with(authRole("DEAN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"no\"}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workflow/dean/approve-batch").with(authRole("DEAN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[10],\"signatureBase64\":\"sig\"}")).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/workflow/batches/1/forms").with(authRole("DEAN"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workflow/reminders/class-deadline").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/workflow/reminders/dean-deadline").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
    }

    @Test
    void evaluationPeriod_Admin_Dashboard_Notification_Verify_Report_Endpoints() throws Exception {
        when(evaluationPeriodService.searchPeriods(any(), any(), any())).thenReturn(List.of());
        when(evaluationPeriodService.getFormOptions()).thenReturn(EvaluationPeriodFormOptionsResponse.builder().build());
        when(evaluationPeriodService.getPeriodById(1L)).thenReturn(EvaluationPeriodResponse.builder().build());
        when(evaluationPeriodService.createPeriod(eq(1L), any())).thenReturn(EvaluationPeriodResponse.builder().build());
        when(evaluationPeriodService.updatePeriod(eq(1L), eq(1L), any())).thenReturn(EvaluationPeriodResponse.builder().build());
        when(evaluationPeriodService.deactivatePeriod(1L, 1L)).thenReturn(EvaluationPeriodResponse.builder().build());
        when(evaluationPeriodService.activatePeriod(1L, 1L)).thenReturn(EvaluationPeriodResponse.builder().build());
        when(evaluationPeriodService.openPeriod(1L, 1L)).thenReturn(EvaluationPeriodResponse.builder().build());
        when(evaluationPeriodService.extendDeadline(eq(1L), eq(1L), any())).thenReturn(EvaluationPeriodResponse.builder().build());
        when(evaluationPeriodService.closePeriod(1L, 1L)).thenReturn(EvaluationPeriodResponse.builder().build());
        when(evaluationPeriodService.searchPeriods(null, null, EvaluationPeriodStatus.DANG_MO)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/admin/evaluation-periods").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/evaluation-periods/form-options").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/evaluation-periods/1").with(authRole("ADMIN"))).andExpect(status().isOk());
        String epJson = "{\"periodCode\":\"P1\",\"semesterId\":1,\"formVersionId\":1,\"applicationScope\":\"Toàn trường\",\"startDate\":\"2026-09-01\",\"studentDeadline\":\"2026-09-10\",\"classDeadline\":\"2026-09-17\",\"deanDeadline\":\"2026-09-24\"}";
        mockMvc.perform(post("/api/v1/admin/evaluation-periods").with(authRole("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(epJson)).andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/admin/evaluation-periods/1").with(authRole("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(epJson)).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/admin/evaluation-periods/1").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/evaluation-periods/1/deactivate").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/evaluation-periods/1/activate").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/evaluation-periods/1/open").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/evaluation-periods/1/extend").with(authRole("ADMIN")).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/evaluation-periods/1/close").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/evaluation-periods/active").with(authRole("STUDENT"))).andExpect(status().isOk());

        when(adminApprovalService.getPendingQueue(anyString())).thenReturn(List.of());
        mockMvc.perform(get("/api/v1/admin/pending-queue").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/pending-queue/FORM_VERSION/1/approve").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/pending-queue/FORM_VERSION/1/reject").with(authRole("ADMIN")).with(csrf())).andExpect(status().isOk());

        when(dashboardService.getAdminDashboard()).thenReturn(AdminDashboardResponse.builder().build());
        when(dashboardService.getDeanDashboard(1L)).thenReturn(DeanDashboardResponse.builder().build());
        when(dashboardService.getClassLeaderDashboard(1L)).thenReturn(ClassLeaderDashboardResponse.builder().build());
        when(dashboardService.getStudentDashboard(1L)).thenReturn(StudentDashboardResponse.builder().build());
        mockMvc.perform(get("/api/v1/dashboard/admin").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/dashboard/dean").with(authRole("DEAN"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/dashboard/class-leader").with(authRole("CLASS_LEADER"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/dashboard/student").with(authRole("STUDENT"))).andExpect(status().isOk());

        when(notificationService.getNotifications(eq(1L), any())).thenReturn(Map.of("data", List.of()));
        mockMvc.perform(get("/api/v1/notifications").with(authRole("STUDENT"))).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/notifications/1/read").with(authRole("STUDENT")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/notifications/read-all").with(authRole("STUDENT")).with(csrf())).andExpect(status().isOk());

        when(publicVerifyService.getVerifyInfo(1L)).thenReturn(new PublicVerifyResponse());
        when(publicVerifyService.checkPdfDetailed(eq(1L), any())).thenReturn(Map.of("valid", true, "result", "Khớp", "uploadedHash", "h"));
        when(publicVerifyService.checkPdfStandalone(any())).thenReturn(Map.of("valid", true, "result", "Khớp", "uploadedHash", "h"));
        mockMvc.perform(get("/api/v1/public/verify/1").with(authRole("STUDENT"))).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/public/verify/1/check").file(new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-1.4".getBytes())).with(authRole("STUDENT")).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(multipart("/api/v1/public/verify/check").file(new MockMultipartFile("file", "a.pdf", "application/pdf", "%PDF-1.4".getBytes())).with(authRole("STUDENT")).with(csrf())).andExpect(status().isOk());

        when(reportService.getAggregate(any(), any(), any(), any(), any(), anyInt(), anyInt())).thenReturn(new PageImpl<>(List.of()));
        when(reportService.exportExcel(any(), any(), any(), any(), any())).thenReturn(new ByteArrayInputStream("xlsx".getBytes()));
        when(reportService.exportProofsZip(1L)).thenReturn(new InputStreamResource(new ByteArrayInputStream("zip".getBytes())));
        when(reportService.getSignedPdfUrl(1L)).thenReturn("signed.pdf");
        when(storageService.getFileBytes("signed-pdfs", "signed.pdf")).thenReturn("pdf".getBytes());

        mockMvc.perform(get("/api/v1/reports/aggregate").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/reports/export-excel").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/reports/forms/1/proofs").with(authRole("ADMIN"))).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/reports/forms/1/pdf").with(authRole("ADMIN"))).andExpect(status().isOk());
    }
}
