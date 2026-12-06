package vn.edu.drl.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.drl.backend.service.impl.LocalFileSystemStorageService;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class LocalFileSystemStorageServiceTest {

    private LocalFileSystemStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new LocalFileSystemStorageService();
        storageService.init();
    }

    @Test
    void uploadAndDownloadAndDeleteFile_Success() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "my proof?.pdf", "application/pdf", "hello-pdf".getBytes(StandardCharsets.UTF_8));
        String key = storageService.uploadFile(file, "proofs");
        assertNotNull(key);
        assertTrue(key.endsWith("_my_proof_.pdf"));

        byte[] loaded = storageService.getFileBytes("proofs", key);
        assertArrayEquals("hello-pdf".getBytes(StandardCharsets.UTF_8), loaded);
        assertNotNull(storageService.getPresignedUrl("proofs", key));
    }

    @Test
    void uploadBytes_HandlesContentTypes() throws Exception {
        String pdfKey = storageService.uploadBytes("pdf".getBytes(), "signed-pdfs", "application/pdf");
        assertTrue(pdfKey.endsWith(".pdf"));

        String pngKey = storageService.uploadBytes("png".getBytes(), "signatures", "image/png");
        assertTrue(pngKey.endsWith(".png"));

        String otherKey = storageService.uploadBytes("bin".getBytes(), "proofs", "application/octet-stream");
        assertNotNull(otherKey);
        assertArrayEquals("bin".getBytes(), storageService.getFileBytes("proofs", otherKey));

        assertEquals(0, storageService.getFileBytes("proofs", "non-existent-file-123").length);
    }
}
