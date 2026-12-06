package vn.edu.drl.backend.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.junit.jupiter.api.Test;
import vn.edu.drl.backend.service.engine.PadesSignatureEngine;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class PadesSignatureEngineTest {

    @Test
    public void testPadesSigningProducesValidSignatureDictionary() throws Exception {
        // 1. Generate clean minimal PDF in memory
        byte[] originalPdf;
        try (PDDocument doc = new PDDocument()) {
            doc.addPage(new PDPage());
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.save(baos);
            originalPdf = baos.toByteArray();
        }

        // 2. Initialize PadesSignatureEngine
        PadesSignatureEngine engine = new PadesSignatureEngine();
        engine.init();

        // 3. Sign the PDF
        byte[] signedPdf = engine.signPdf(
                originalPdf,
                "Xác nhận Bảng Điểm Rèn Luyện Sinh Viên",
                "Hà Nội, Việt Nam",
                "Trường Đại học Việt Nhật (VJU) - ĐHQGHN"
        );

        assertNotNull(signedPdf);
        assertTrue(signedPdf.length > originalPdf.length);

        // 4. Verify PAdES / PKCS#7 signature dictionary using PDFBox
        try (PDDocument signedDoc = Loader.loadPDF(signedPdf)) {
            List<PDSignature> signatures = signedDoc.getSignatureDictionaries();
            assertEquals(1, signatures.size(), "Should have exactly 1 digital signature dictionary");

            PDSignature sig = signedDoc.getLastSignatureDictionary();
            assertNotNull(sig);
            assertEquals("Adobe.PPKLite", sig.getFilter());
            assertEquals("adbe.pkcs7.detached", sig.getSubFilter());
            assertTrue(sig.getName().contains("Đại học Việt Nhật"));
            assertEquals("Xác nhận Bảng Điểm Rèn Luyện Sinh Viên", sig.getReason());
            assertEquals("Hà Nội, Việt Nam", sig.getLocation());

            int[] byteRange = sig.getByteRange();
            assertNotNull(byteRange);
            assertEquals(4, byteRange.length);
            assertTrue(byteRange[0] == 0);
            assertTrue(byteRange[1] > 0);
            assertTrue(byteRange[2] > byteRange[1]);
            assertTrue(byteRange[3] > 0);
        }
    }

    @Test
    public void testSignPdf_Uninitialized_ReturnsOriginalBytes() {
        PadesSignatureEngine engine = new PadesSignatureEngine();
        byte[] sample = "sample-pdf".getBytes();
        assertArrayEquals(sample, engine.signPdf(sample));
    }

    @Test
    public void testSignPdf_InvalidPdf_FallsBackToOriginalBytes() {
        PadesSignatureEngine engine = new PadesSignatureEngine();
        engine.init();
        byte[] invalid = "not-a-valid-pdf".getBytes();
        byte[] result = engine.signPdf(invalid, null, null, null);
        assertArrayEquals(invalid, result);
    }

    @Test
    public void testInit_WithBase64Keystore_SuccessAndInvalidFallback() throws Exception {
        java.security.KeyPairGenerator kpg = java.security.KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        java.security.KeyPair kp = kpg.generateKeyPair();

        org.bouncycastle.asn1.x500.X500Name dn = new org.bouncycastle.asn1.x500.X500Name("CN=Test VJU");
        java.math.BigInteger serial = java.math.BigInteger.valueOf(System.currentTimeMillis());
        java.util.Date notBefore = new java.util.Date(System.currentTimeMillis() - 10000L);
        java.util.Date notAfter = new java.util.Date(System.currentTimeMillis() + 86400000L);
        org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder certBuilder =
                new org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(dn, serial, notBefore, notAfter, dn, kp.getPublic());
        org.bouncycastle.operator.ContentSigner signer =
                new org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256WithRSA").build(kp.getPrivate());
        java.security.cert.X509Certificate cert = new org.bouncycastle.cert.jcajce.JcaX509CertificateConverter()
                .getCertificate(certBuilder.build(signer));

        java.security.KeyStore ks = java.security.KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry("alias", kp.getPrivate(), "pass123".toCharArray(), new java.security.cert.Certificate[]{cert});
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ks.store(baos, "pass123".toCharArray());
        String b64 = java.util.Base64.getEncoder().encodeToString(baos.toByteArray());

        PadesSignatureEngine engine = new PadesSignatureEngine();
        org.springframework.test.util.ReflectionTestUtils.setField(engine, "keystoreBase64", b64);
        org.springframework.test.util.ReflectionTestUtils.setField(engine, "keystorePassword", "pass123");
        engine.init();

        byte[] sample;
        try (PDDocument doc = new PDDocument()) {
            doc.addPage(new PDPage());
            ByteArrayOutputStream pdfOut = new ByteArrayOutputStream();
            doc.save(pdfOut);
            sample = pdfOut.toByteArray();
        }
        assertTrue(engine.signPdf(sample).length > sample.length);

        // Invalid base64 falls back to self-signed cert
        PadesSignatureEngine fallbackEngine = new PadesSignatureEngine();
        org.springframework.test.util.ReflectionTestUtils.setField(fallbackEngine, "keystoreBase64", "invalid-b64!!!");
        org.springframework.test.util.ReflectionTestUtils.setField(fallbackEngine, "keystorePassword", "pass");
        fallbackEngine.init();
        assertNotNull(fallbackEngine.signPdf(sample));
    }
}
