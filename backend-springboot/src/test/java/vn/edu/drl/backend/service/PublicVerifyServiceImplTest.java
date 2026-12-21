package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dto.response.PublicVerifyResponse;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.ScoreForm;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.engine.PdfHashEngine;
import vn.edu.drl.backend.service.impl.PublicVerifyServiceImpl;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PublicVerifyServiceImplTest {

    @Mock
    private ScoreFormRepository scoreFormRepository;
    @Mock
    private PdfHashEngine hashEngine;

    @InjectMocks
    private PublicVerifyServiceImpl service;

    @Test
    void getVerifyInfo_ApprovedForm_MasksStudentCode() {
        User student = new User();
        student.setUserCode("202600123");

        ScoreForm form = new ScoreForm();
        form.setId(1L);
        form.setStatus(ScoreFormStatus.DEAN_APPROVED);
        form.setStudent(student);
        form.setPdfHashSha256("abc123");
        form.setUpdatedAt(Instant.now());

        when(scoreFormRepository.findById(1L)).thenReturn(Optional.of(form));

        PublicVerifyResponse res = service.getVerifyInfo(1L);
        assertEquals("DEAN_APPROVED", res.getStatus());
        assertEquals("202****", res.getStudentCodeMasked());
        assertEquals("abc123", res.getHash());
        assertTrue(res.getIsPadesCertified());
    }

    @Test
    void getVerifyInfo_NotApproved_ReturnsUncertifiedStatus() {
        User student = new User();
        student.setUserCode("202600123");

        ScoreForm form = new ScoreForm();
        form.setId(2L);
        form.setStatus(ScoreFormStatus.DRAFT);
        form.setStudent(student);
        when(scoreFormRepository.findById(2L)).thenReturn(Optional.of(form));

        PublicVerifyResponse res = service.getVerifyInfo(2L);
        assertEquals("DRAFT", res.getStatus());
        assertEquals("202****", res.getStudentCodeMasked());
        assertFalse(res.getIsPadesCertified());
        assertNull(res.getHash());
    }

    @Test
    void getVerifyInfo_NotFound_ThrowsException() {
        when(scoreFormRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(java.util.NoSuchElementException.class, () -> service.getVerifyInfo(99L));
    }

    @Test
    void checkPdf_MatchingAndNonMatching_AndRejectsNonPdf() throws Exception {
        ScoreForm form = new ScoreForm();
        form.setId(1L);
        form.setStatus(ScoreFormStatus.DEAN_APPROVED);
        form.setPdfHashSha256("hash-ok");
        when(scoreFormRepository.findById(1L)).thenReturn(Optional.of(form));

        MockMultipartFile file = new MockMultipartFile("file", "test.pdf", "application/pdf", "%PDF-1.4\ncontent".getBytes());
        when(hashEngine.hashPdf(file.getBytes())).thenReturn("hash-ok");
        assertTrue(service.checkPdf(1L, file));

        when(hashEngine.hashPdf(file.getBytes())).thenReturn("hash-other");
        assertFalse(service.checkPdf(1L, file));

        form.setStatus(ScoreFormStatus.DRAFT);
        assertFalse(service.checkPdf(1L, file));

        MockMultipartFile nonPdf = new MockMultipartFile("file", "note.txt", "text/plain", "hello".getBytes());
        assertThrows(vn.edu.drl.backend.exception.BusinessException.class, () -> service.checkPdf(1L, nonPdf));
        assertThrows(vn.edu.drl.backend.exception.BusinessException.class, () -> service.checkPdfStandalone(null));
    }

    @Test
    void checkPdfStandalone_MatchesByHashWithoutFormId() throws Exception {
        User student = new User();
        student.setUserCode("202600999");
        ScoreForm form = new ScoreForm();
        form.setId(42L);
        form.setStatus(ScoreFormStatus.DEAN_APPROVED);
        form.setStudent(student);
        form.setPdfHashSha256("hash-standalone");

        MockMultipartFile file = new MockMultipartFile("file", "signed.pdf", "application/pdf", "%PDF-1.7\ndata".getBytes());
        when(hashEngine.hashPdf(file.getBytes())).thenReturn("hash-standalone");
        when(scoreFormRepository.findByPdfHashSha256("hash-standalone")).thenReturn(Optional.of(form));

        var result = service.checkPdfStandalone(file);
        assertEquals(Boolean.TRUE, result.get("valid"));
        assertEquals(42L, result.get("scoreFormId"));
        assertEquals("hash-standalone", result.get("uploadedHash"));
    }
}
