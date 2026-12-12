package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import vn.edu.drl.backend.dao.EmailLogRepository;
import vn.edu.drl.backend.model.EmailLog;
import vn.edu.drl.backend.service.impl.BrevoEmailDispatcher;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BrevoEmailDispatcherTest {

    @Mock
    private EmailLogRepository emailLogRepository;

    @InjectMocks
    private BrevoEmailDispatcher dispatcher;

    @Test
    void sendEmailRawAsync_BlankEmail_Skips() {
        dispatcher.sendEmailRawAsync("   ", "User", "Sub", "<p>Hi</p>", "TPL", null, null);
        verifyNoInteractions(emailLogRepository);
        dispatcher.sendEmailRawAsync(null, "User", "Sub", "<p>Hi</p>", "TPL", null, null);
        verifyNoInteractions(emailLogRepository);
    }

    @Test
    void sendEmailRawAsync_DisabledOrNoKey_LogsSimulatedSent() {
        ReflectionTestUtils.setField(dispatcher, "enabled", false);
        ReflectionTestUtils.setField(dispatcher, "apiKey", "");

        dispatcher.sendEmailRawAsync("user@vju.ac.vn", "User", "Subject", "<p>Body</p>", "TPL", null, null);

        ArgumentCaptor<EmailLog> captor = ArgumentCaptor.forClass(EmailLog.class);
        verify(emailLogRepository).save(captor.capture());
        EmailLog saved = captor.getValue();
        assertEquals("SIMULATED_SENT", saved.getStatus());
        assertEquals("user@vju.ac.vn", saved.getRecipientEmail());
        assertTrue(saved.getBrevoMessageId().startsWith("mock-msg-"));
    }

    @Test
    void sendEmailRawAsync_EnabledWithInvalidUrl_LogsFailedAndHandlesSaveError() {
        ReflectionTestUtils.setField(dispatcher, "enabled", true);
        ReflectionTestUtils.setField(dispatcher, "apiKey", "xkeysib-real-looking-key");
        ReflectionTestUtils.setField(dispatcher, "senderEmail", "no-reply@vju.ac.vn");
        ReflectionTestUtils.setField(dispatcher, "senderName", "VJU");
        ReflectionTestUtils.setField(dispatcher, "apiUrl", "http://127.0.0.1:1/unreachable");

        when(emailLogRepository.save(any(EmailLog.class))).thenThrow(new RuntimeException("DB error"));

        assertDoesNotThrow(() -> dispatcher.sendEmailRawAsync(
                "user@vju.ac.vn", "User", "Subject", "<p>Body</p>", "TPL", "file.pdf", "AQID"));

        ArgumentCaptor<EmailLog> captor = ArgumentCaptor.forClass(EmailLog.class);
        verify(emailLogRepository).save(captor.capture());
        assertEquals("FAILED", captor.getValue().getStatus());
    }

    @Test
    void sendEmailRawAsync_PlaceholderKey_LogsSimulatedSent() {
        ReflectionTestUtils.setField(dispatcher, "enabled", true);
        ReflectionTestUtils.setField(dispatcher, "apiKey", "your_brevo_api_key");

        dispatcher.sendEmailRawAsync("user@vju.ac.vn", null, "Subject", "<p>Body</p>", "TPL", null, null);

        ArgumentCaptor<EmailLog> captor = ArgumentCaptor.forClass(EmailLog.class);
        verify(emailLogRepository).save(captor.capture());
        assertEquals("SIMULATED_SENT", captor.getValue().getStatus());
        assertEquals("", captor.getValue().getRecipientName());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void sendEmailRawAsync_WithMockedRestClient_LogsSent() {
        org.springframework.web.client.RestClient mockClient = mock(org.springframework.web.client.RestClient.class);
        org.springframework.web.client.RestClient.RequestBodyUriSpec uriSpec = mock(org.springframework.web.client.RestClient.RequestBodyUriSpec.class);
        org.springframework.web.client.RestClient.RequestBodySpec bodySpec = mock(org.springframework.web.client.RestClient.RequestBodySpec.class);
        org.springframework.web.client.RestClient.ResponseSpec respSpec = mock(org.springframework.web.client.RestClient.ResponseSpec.class);

        when(mockClient.post()).thenReturn(uriSpec);
        when(uriSpec.uri(anyString())).thenReturn(bodySpec);
        when(bodySpec.header(anyString(), anyString())).thenReturn(bodySpec);
        when(bodySpec.contentType(any())).thenReturn(bodySpec);
        when(bodySpec.body(any(Object.class))).thenReturn(bodySpec);
        when(bodySpec.retrieve()).thenReturn(respSpec);
        when(respSpec.body(String.class)).thenReturn("{\"messageId\":\"<ok-123>\"}");

        BrevoEmailDispatcher customDispatcher = new BrevoEmailDispatcher(emailLogRepository) {
            @Override
            protected org.springframework.web.client.RestClient createRestClient() {
                return mockClient;
            }
        };
        ReflectionTestUtils.setField(customDispatcher, "enabled", true);
        ReflectionTestUtils.setField(customDispatcher, "apiKey", "xkeysib-real");
        ReflectionTestUtils.setField(customDispatcher, "senderEmail", "no-reply@vju.ac.vn");
        ReflectionTestUtils.setField(customDispatcher, "senderName", "VJU");
        ReflectionTestUtils.setField(customDispatcher, "apiUrl", "https://api.brevo.com/v3/smtp/email");

        customDispatcher.sendEmailRawAsync("user@vju.ac.vn", "User", "Sub", "<p>Hi</p>", "TPL", "a.pdf", "AQID");

        ArgumentCaptor<EmailLog> captor = ArgumentCaptor.forClass(EmailLog.class);
        verify(emailLogRepository).save(captor.capture());
        assertEquals("SENT", captor.getValue().getStatus());
        assertEquals("<ok-123>", captor.getValue().getBrevoMessageId());
    }
}
