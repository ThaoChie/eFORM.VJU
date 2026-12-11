package vn.edu.drl.backend.service.interfaces;

import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.dto.request.CompleteProfileRequest;
import vn.edu.drl.backend.dto.request.ProfileCorrectionRequestDto;
import vn.edu.drl.backend.dto.response.AuthUserResponse;
import vn.edu.drl.backend.dto.response.ProfileCorrectionResponse;

import java.util.List;
import java.util.Map;

public interface ProfileService {
    Map<String, Object> getProfileOptions();
    AuthUserResponse completeProfile(Long userId, CompleteProfileRequest request);
    AuthUserResponse uploadProfileSignature(Long userId, MultipartFile file);
    Map<String, String> uploadCorrectionProof(Long userId, MultipartFile file);
    ProfileCorrectionResponse submitCorrectionRequest(Long userId, ProfileCorrectionRequestDto request);
    List<ProfileCorrectionResponse> getMyCorrectionRequests(Long userId);
}
