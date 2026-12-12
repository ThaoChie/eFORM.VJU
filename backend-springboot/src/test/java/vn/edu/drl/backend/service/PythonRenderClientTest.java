package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import vn.edu.drl.backend.service.engine.PythonRenderClient;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PythonRenderClientTest {

    @Mock
    private RestTemplate restTemplate;

    @Test
    void renderPdf_WhenRemoteSucceeds_ReturnsRemoteBytes() {
        byte[] expected = "%PDF-1.4 remote".getBytes(StandardCharsets.ISO_8859_1);
        when(restTemplate.postForEntity(eq("http://localhost:8000/render"), any(HttpEntity.class), eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(expected));

        PythonRenderClient client = new PythonRenderClient(restTemplate, "http://localhost:8000/render");
        byte[] result = client.renderPdf(Map.of("studentName", "Nguyen Van A"));

        assertArrayEquals(expected, result);
    }

    @Test
    void renderPdf_WhenRemoteReturnsNullBody_ReturnsFallbackPdf() {
        when(restTemplate.postForEntity(eq("http://localhost:8000/render"), any(HttpEntity.class), eq(byte[].class)))
                .thenReturn(ResponseEntity.ok(null));

        PythonRenderClient client = new PythonRenderClient(restTemplate, "http://localhost:8000/render");
        byte[] result = client.renderPdf(Map.of());

        String text = new String(result, StandardCharsets.ISO_8859_1);
        assertTrue(text.startsWith("%PDF-1.4"));
        assertTrue(text.contains("[[SIG_STUDENT]]"));
    }

    @Test
    void renderPdf_WhenRemoteThrows_ReturnsFallbackPdf() {
        when(restTemplate.postForEntity(eq("http://localhost:8000/render"), any(HttpEntity.class), eq(byte[].class)))
                .thenThrow(new RestClientException("Connection refused"));

        PythonRenderClient client = new PythonRenderClient(restTemplate, "http://localhost:8000/render");
        byte[] result = client.renderPdf(Map.of());

        String text = new String(result, StandardCharsets.ISO_8859_1);
        assertTrue(text.startsWith("%PDF-1.4"));
        assertTrue(text.contains("[[SIG_DEAN]]"));
    }
}
