package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import vn.edu.drl.backend.service.engine.PdfHashEngine;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class PdfHashEngineTest {

    private final PdfHashEngine engine = new PdfHashEngine();

    @Test
    void hashPdf_ReturnsConsistentSha256Hex() {
        byte[] data = "Sample PDF content".getBytes(StandardCharsets.UTF_8);
        String hash1 = engine.hashPdf(data);
        String hash2 = engine.hashPdf(data);

        assertNotNull(hash1);
        assertEquals(64, hash1.length());
        assertEquals(hash1, hash2);
        assertTrue(hash1.matches("[0-9a-f]{64}"));
    }

    @Test
    void hashPdf_DifferentInputsProduceDifferentHashes() {
        String h1 = engine.hashPdf(new byte[]{0, 1, 2});
        String h2 = engine.hashPdf(new byte[]{0, 1, 3});
        assertNotEquals(h1, h2);
    }

    @Test
    void hashPdf_NullInputThrowsRuntimeException() {
        assertThrows(RuntimeException.class, () -> engine.hashPdf(null));
    }
}
