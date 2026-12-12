package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import vn.edu.drl.backend.service.engine.EmailTemplateBuilder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EmailTemplateBuilderTest {

    @Test
    void buildAllTemplates_IncludeEscapedContent() {
        String created = EmailTemplateBuilder.buildAccountCreatedEmail(
                "Nguyen <A>", "a@vju.ac.vn", "Temp&123", "https://example.com/login");
        assertTrue(created.contains("Nguyen &lt;A&gt;"));
        assertTrue(created.contains("Temp&amp;123"));

        String reset = EmailTemplateBuilder.buildPasswordResetEmail(
                "User", "123456", "https://example.com/reset");
        assertTrue(reset.contains("123456"));

        String sigPerm = EmailTemplateBuilder.buildSignaturePermissionGrantedEmail(
                "User", "10/12/2026", "https://example.com/sig");
        assertTrue(sigPerm.contains("10/12/2026"));

        String period = EmailTemplateBuilder.buildNewEvaluationPeriodEmail(
                "Student", "HK1", "2026-2027", "30/12/2026", "https://example.com/compose");
        assertTrue(period.contains("HK1"));

        String rejected = EmailTemplateBuilder.buildFormRejectedEmail(
                "Student", "Khoa", "Thiếu minh chứng", "https://example.com/edit");
        assertTrue(rejected.contains("Thiếu minh chứng"));

        String official = EmailTemplateBuilder.buildOfficialResultEmail(
                "Student", "HK1", new BigDecimal("85.50"), "Tốt", "abc123", "https://example.com/portal");
        assertTrue(official.contains("85.5"));
        assertTrue(official.contains("abc123"));

        String officialNullScore = EmailTemplateBuilder.buildOfficialResultEmail(
                null, "HK1", null, "Kém", "hash", "https://example.com/portal");
        assertTrue(officialNullScore.contains("0 điểm"));

        List<String> manyStudents = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            manyStudents.add("SV " + i);
        }
        String classReminder = EmailTemplateBuilder.buildClassLeaderReminderEmail(
                "Leader", "VJU-IT1", manyStudents, "https://example.com/queue");
        assertTrue(classReminder.contains("và 5 sinh viên khác"));

        String classRejected = EmailTemplateBuilder.buildClassLeaderFormRejectedNoticeEmail(
                "Leader", "VJU-IT1", "SV A", "SV001", "Sai điểm", "https://example.com/queue");
        assertTrue(classRejected.contains("SV001"));

        String deanReminder = EmailTemplateBuilder.buildDeanReminderEmail(
                "Dean", "Khoa CNTT", 12, "https://example.com/batch");
        assertTrue(deanReminder.contains("12 phiếu"));

        String pwdChanged = EmailTemplateBuilder.buildPasswordChangedEmail("User", "https://example.com/login");
        assertTrue(pwdChanged.contains("cập nhật thành công"));

        String sigChanged = EmailTemplateBuilder.buildSignatureChangedEmail("User", "abc123", "https://example.com/sig");
        assertTrue(sigChanged.contains("abc123"));
    }
}
