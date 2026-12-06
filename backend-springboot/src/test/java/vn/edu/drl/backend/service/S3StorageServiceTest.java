package vn.edu.drl.backend.service;

import io.minio.GetObjectResponse;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import vn.edu.drl.backend.service.impl.S3StorageService;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class S3StorageServiceTest {

    @Mock
    private MinioClient minioClient;

    private S3StorageService service;

    @BeforeEach
    void setUp() {
        service = new S3StorageService();
        ReflectionTestUtils.setField(service, "endpoint", "http://localhost:9000");
        ReflectionTestUtils.setField(service, "accessKey", "minioadmin");
        ReflectionTestUtils.setField(service, "secretKey", "minioadmin");
        service.init();
        ReflectionTestUtils.setField(service, "minioClient", minioClient);
        ReflectionTestUtils.setField(service, "s3Available", true);
    }

    @Test
    void uploadFileAndBytes_WithS3AndFallback() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "test file.pdf", "application/pdf", "pdf-data".getBytes(StandardCharsets.UTF_8));
        String key = service.uploadFile(file, "proofs");
        assertNotNull(key);
        verify(minioClient).putObject(any(PutObjectArgs.class));

        String bytesKey = service.uploadBytes("png".getBytes(), "signatures", "image/png");
        assertTrue(bytesKey.endsWith(".png"));

        String pdfKey = service.uploadBytes("pdf".getBytes(), "signed-pdfs", "application/pdf");
        assertTrue(pdfKey.endsWith(".pdf"));

        // Presigned URL success & fallback
        when(minioClient.getPresignedObjectUrl(any())).thenReturn("https://s3/presigned");
        assertEquals("https://s3/presigned", service.getPresignedUrl("proofs", key));

        when(minioClient.getPresignedObjectUrl(any())).thenThrow(new RuntimeException("S3 down"));
        assertEquals("/api/v1/editor/proofs/" + key, service.getPresignedUrl("proofs", key));

        // getFileBytes from S3
        GetObjectResponse resp = mock(GetObjectResponse.class);
        when(resp.readAllBytes()).thenReturn("from-s3".getBytes());
        when(minioClient.getObject(any())).thenReturn(resp);
        assertArrayEquals("from-s3".getBytes(), service.getFileBytes("proofs", key));

        // getFileBytes fallback to local disk when S3 throws
        when(minioClient.getObject(any())).thenThrow(new RuntimeException("S3 down"));
        assertArrayEquals("pdf-data".getBytes(StandardCharsets.UTF_8), service.getFileBytes("proofs", key));

        // getFileBytes missing file returns empty
        assertEquals(0, service.getFileBytes("proofs", "definitely-missing-xyz-999").length);

        // init with blank endpoint disables s3
        S3StorageService localOnly = new S3StorageService();
        ReflectionTestUtils.setField(localOnly, "endpoint", "");
        localOnly.init();
        assertEquals("/api/v1/editor/proofs/abc", localOnly.getPresignedUrl("proofs", "abc"));
    }
}
