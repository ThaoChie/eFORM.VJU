package vn.edu.drl.backend.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import vn.edu.drl.backend.service.engine.PdfLockEngine;

import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class PdfLockEngineTest {

    private final PdfLockEngine engine = new PdfLockEngine();

    @Test
    void lockPdf_ValidPdf_ProducesEncryptedPdf() throws Exception {
        byte[] rawPdf;
        try (PDDocument doc = new PDDocument()) {
            doc.addPage(new PDPage());
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.save(baos);
            rawPdf = baos.toByteArray();
        }

        byte[] locked = engine.lockPdf(rawPdf);
        assertNotNull(locked);
        assertTrue(locked.length > 0);

        try (PDDocument loaded = Loader.loadPDF(locked)) {
            assertTrue(loaded.isEncrypted());
            assertFalse(loaded.getCurrentAccessPermission().canModify());
            assertFalse(loaded.getCurrentAccessPermission().canExtractContent());
        }
    }

    @Test
    void lockPdf_InvalidBytes_ThrowsRuntimeException() {
        assertThrows(RuntimeException.class, () -> engine.lockPdf("not-a-pdf".getBytes()));
    }
}
