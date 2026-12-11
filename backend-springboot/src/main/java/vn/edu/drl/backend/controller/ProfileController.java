package vn.edu.drl.backend.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.Wrapper.ApiResponse;
import vn.edu.drl.backend.dto.request.CompleteProfileRequest;
import vn.edu.drl.backend.dto.request.ProfileCorrectionRequestDto;
import vn.edu.drl.backend.dto.response.AuthUserResponse;
import vn.edu.drl.backend.dto.response.ProfileCorrectionResponse;
import vn.edu.drl.backend.security.SecurityUtils;
import vn.edu.drl.backend.service.interfaces.ProfileService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/profile")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class ProfileController {

    private final ProfileService profileService;

    @GetMapping("/options")
    public ApiResponse<Map<String, Object>> getProfileOptions() {
        return ApiResponse.success(profileService.getProfileOptions());
    }

    @PutMapping("/complete")
    public ApiResponse<AuthUserResponse> completeProfile(@RequestBody CompleteProfileRequest request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        return ApiResponse.success(profileService.completeProfile(currentUserId, request));
    }

    @PostMapping("/signature")
    public ApiResponse<AuthUserResponse> uploadProfileSignature(@RequestParam("file") MultipartFile file) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        return ApiResponse.success(profileService.uploadProfileSignature(currentUserId, file));
    }

    @PostMapping("/correction-requests/proof")
    public ApiResponse<Map<String, String>> uploadCorrectionProof(@RequestParam("file") MultipartFile file) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        return ApiResponse.success(profileService.uploadCorrectionProof(currentUserId, file));
    }

    @PostMapping("/correction-requests")
    public ApiResponse<ProfileCorrectionResponse> submitCorrectionRequest(
            @Valid @RequestBody ProfileCorrectionRequestDto request) {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        return ApiResponse.success(profileService.submitCorrectionRequest(currentUserId, request));
    }

    @GetMapping("/correction-requests/me")
    public ApiResponse<List<ProfileCorrectionResponse>> getMyCorrectionRequests() {
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new RuntimeException("UNAUTHORIZED");
        }
        return ApiResponse.success(profileService.getMyCorrectionRequests(currentUserId));
    }
}
