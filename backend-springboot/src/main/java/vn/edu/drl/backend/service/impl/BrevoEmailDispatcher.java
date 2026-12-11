package vn.edu.drl.backend.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import vn.edu.drl.backend.dao.EmailLogRepository;
import vn.edu.drl.backend.model.EmailLog;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Dispatcher bất đồng bộ chuyên trách gọi Brevo Transactional Email API và ghi nhận EmailLog.
 * Tách riêng khỏi {@link BrevoEmailServiceImpl} để đảm bảo proxy @Async hoạt động đúng
 * và việc đọc dữ liệu từ JPA lazy entities hoàn tất trước khi chuyển sang thread nền.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BrevoEmailDispatcher {

    private final EmailLogRepository emailLogRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${brevo.api-key:}")
    private String apiKey;

    @Value("${brevo.sender-email:no-reply@vju.ac.vn}")
    private String senderEmail;

    @Value("${brevo.sender-name:Trường Đại học Việt Nhật (VJU) - Hệ thống ĐRL}")
    private String senderName;

    @Value("${brevo.api-url:https://api.brevo.com/v3/smtp/email}")
    private String apiUrl;

    @Value("${brevo.enabled:true}")
    private boolean enabled;

    protected RestClient createRestClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(15_000);
        return RestClient.builder().requestFactory(factory).build();
    }

    @Async
    public void sendEmailRawAsync(
            String toEmail,
            String toName,
            String subject,
            String htmlContent,
            String templateType,
            String attachmentName,
            String attachmentBase64
    ) {
        if (toEmail == null || toEmail.trim().isEmpty()) {
            log.warn("Bỏ qua gửi email do địa chỉ người nhận trống");
            return;
        }

        EmailLog emailLog = EmailLog.builder()
                .recipientEmail(toEmail.trim())
                .recipientName(toName != null ? toName.trim() : "")
                .subject(subject)
                .templateType(templateType)
                .status("PENDING")
                .build();

        // 1. Kiểm tra cấu hình API Key
        boolean hasValidKey = apiKey != null
                && !apiKey.trim().isEmpty()
                && !apiKey.contains("your_brevo_api_key");
        if (!enabled || !hasValidKey) {
            log.warn("[BREVO SIMULATED] BREVO_API_KEY chưa cấu hình hoặc BREVO_ENABLED=false. Không gửi email thật tới {}: {}", toEmail, subject);
            emailLog.setStatus("SIMULATED_SENT");
            emailLog.setBrevoMessageId("mock-msg-" + UUID.randomUUID());
            emailLog.setSentAt(Instant.now());
            saveLogSafely(emailLog);
            return;
        }

        // 2. Gọi Brevo Transactional Email REST API
        try {
            RestClient restClient = createRestClient();

            Map<String, Object> payload = new HashMap<>();
            payload.put("sender", Map.of("name", senderName, "email", senderEmail.trim()));
            payload.put("to", List.of(Map.of("email", toEmail.trim(), "name", toName != null ? toName.trim() : toEmail.trim())));
            payload.put("subject", subject);
            payload.put("htmlContent", htmlContent);

            if (attachmentName != null && attachmentBase64 != null && !attachmentBase64.trim().isEmpty()) {
                payload.put("attachment", List.of(Map.of(
                        "name", attachmentName,
                        "content", attachmentBase64
                )));
            }

            int maxAttempts = 3;
            String responseBody = null;
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                try {
                    responseBody = restClient.post()
                            .uri(apiUrl)
                            .header("api-key", apiKey.trim())
                            .header("accept", "application/json")
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(payload)
                            .retrieve()
                            .body(String.class);
                    break;
                } catch (Exception ex) {
                    if (attempt == maxAttempts) {
                        throw ex;
                    }
                    log.warn("[BREVO RETRY {}/{}] Lỗi tạm thời khi gửi email tới {}: {}", attempt, maxAttempts, toEmail, ex.getMessage());
                }
            }

            String messageId = null;
            if (responseBody != null) {
                try {
                    JsonNode jsonNode = objectMapper.readTree(responseBody);
                    if (jsonNode.has("messageId")) {
                        messageId = jsonNode.get("messageId").asText();
                    }
                } catch (Exception ignored) {
                }
            }

            emailLog.setStatus("SENT");
            emailLog.setBrevoMessageId(messageId != null ? messageId : "sent-ok");
            emailLog.setSentAt(Instant.now());
            log.info("[BREVO] Đã gửi email thành công tới {} (sender: {}). MessageId: {}", toEmail, senderEmail, messageId);
        } catch (RestClientResponseException ex) {
            String errDetail = "HTTP " + ex.getStatusCode().value() + ": " + ex.getResponseBodyAsString();
            log.error("[BREVO ERROR] Brevo từ chối gửi email tới {} (sender: {}): {}", toEmail, senderEmail, errDetail);
            emailLog.setStatus("FAILED");
            emailLog.setErrorMessage(errDetail);
        } catch (Exception e) {
            log.error("[BREVO ERROR] Không thể gửi email tới {}: {}", toEmail, e.getMessage(), e);
            emailLog.setStatus("FAILED");
            emailLog.setErrorMessage(e.getMessage());
        } finally {
            saveLogSafely(emailLog);
        }
    }

    private void saveLogSafely(EmailLog emailLog) {
        try {
            emailLogRepository.save(emailLog);
        } catch (Exception ex) {
            log.error("Không thể lưu email_log: {}", ex.getMessage());
        }
    }
}
