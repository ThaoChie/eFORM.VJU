package vn.edu.drl.backend.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.Wrapper.ApiResponse;
import vn.edu.drl.backend.dto.response.PublicVerifyResponse;
import vn.edu.drl.backend.service.interfaces.PublicVerifyService;

@RestController
@RequestMapping("/api/v1/public/verify")
@RequiredArgsConstructor
public class PublicVerifyController {

    private final PublicVerifyService verifyService;

    @GetMapping("/{scoreFormId}")
    public ApiResponse<PublicVerifyResponse> getVerifyInfo(@PathVariable Long scoreFormId) {
        return ApiResponse.success(verifyService.getVerifyInfo(scoreFormId));
    }

    @PostMapping("/{scoreFormId}/check")
    public ApiResponse<java.util.Map<String, Object>> checkPdf(
            @PathVariable Long scoreFormId,
            @RequestParam(value = "file", required = false) MultipartFile file) throws Exception {
        return ApiResponse.success(verifyService.checkPdfDetailed(scoreFormId, file));
    }

    @PostMapping("/check")
    public ApiResponse<java.util.Map<String, Object>> checkPdfStandalone(
            @RequestParam(value = "file", required = false) MultipartFile file) throws Exception {
        return ApiResponse.success(verifyService.checkPdfStandalone(file));
    }
}
