package vn.edu.drl.backend.service.interfaces;

import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.dao.ScoreFormRepository;
import vn.edu.drl.backend.dto.response.PublicVerifyResponse;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.ScoreForm;
import vn.edu.drl.backend.service.engine.PdfHashEngine;


public interface PublicVerifyService {
    PublicVerifyResponse getVerifyInfo(Long scoreFormId);
    boolean checkPdf(Long scoreFormId, MultipartFile file) throws Exception;
    java.util.Map<String, Object> checkPdfDetailed(Long scoreFormId, MultipartFile file) throws Exception;
    java.util.Map<String, Object> checkPdfStandalone(MultipartFile file) throws Exception;
}
