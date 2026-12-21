package vn.edu.drl.backend.service.interfaces;

import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.request.SaveDraftRequest;
import vn.edu.drl.backend.dto.request.SubmitFormRequest;
import vn.edu.drl.backend.dto.response.EditorFormResponse;
import vn.edu.drl.backend.enu.FormVersionStatus;
import vn.edu.drl.backend.enu.NotificationType;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;


public interface EditorService {
    EditorFormResponse getMyForm(Long userId, Long semesterId);
    EditorFormResponse getMyFormById(Long userId, Long formId);
    java.util.List<vn.edu.drl.backend.dto.response.StudentHistoryResponse> getMyHistory(Long userId);
    void saveDraft(Long userId, SaveDraftRequest request);
    String uploadProof(Long userId, Long semesterId, MultipartFile file) throws Exception;
    byte[] getProofBytes(Long userId, String filename) throws Exception;
    String getProofPresignedUrl(Long userId, String filename) throws Exception;
    void submitAndSign(Long userId, SubmitFormRequest request, String ipAddress);
    void cancelDraft(Long userId, Long semesterId);
    byte[] renderPreviewPdf(Long userId, Long semesterId, Map<String, Object> scores, BigDecimal studentTotal);
}
