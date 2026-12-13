package vn.edu.drl.backend.service.impl;

import vn.edu.drl.backend.service.interfaces.*;

import vn.edu.drl.backend.service.interfaces.FormVersionService;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.drl.backend.dao.CriteriaRepository;
import vn.edu.drl.backend.dao.FieldMasterRepository;
import vn.edu.drl.backend.dao.FormVersionRepository;
import vn.edu.drl.backend.dao.SemesterRepository;
import vn.edu.drl.backend.dto.request.FormTemplateRequest;
import vn.edu.drl.backend.dto.response.FormVersionResponse;
import vn.edu.drl.backend.enu.FormVersionStatus;
import vn.edu.drl.backend.model.Criteria;
import vn.edu.drl.backend.model.FieldMaster;
import vn.edu.drl.backend.model.FormVersion;
import vn.edu.drl.backend.model.Semester;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FormVersionServiceImpl implements FormVersionService {
    private final FormVersionRepository formVersionRepository;
    private final SemesterRepository semesterRepository;
    private final FieldMasterRepository fieldMasterRepository;
    private final CriteriaRepository criteriaRepository;
    private final vn.edu.drl.backend.dao.ScoreFormRepository scoreFormRepository;
    private final ObjectMapper objectMapper;

    public List<FormVersionResponse> getTemplates() {
        return formVersionRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<FormVersionResponse> getTemplateVersions(Long id) {
        FormVersion formVersion = formVersionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Template not found"));
        List<FormVersion> versions = formVersionRepository.findByFormCodeOrderByCreatedAtDesc(formVersion.getFormCode());
        if (versions.isEmpty()) {
            versions = List.of(formVersion);
        }
        return versions.stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    public java.util.Map<String, Object> checkDeactivate(Long id) {
        FormVersion formVersion = formVersionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Template not found"));
        long pendingCount = scoreFormRepository.countUnfinishedByFormVersionId(id);
        java.util.Map<String, Object> map = new java.util.HashMap<>();
        map.put("formVersionId", id);
        map.put("pendingCount", pendingCount);
        map.put("canDeactivate", pendingCount == 0);
        return map;
    }

    public FormVersionResponse getTemplateById(Long id) {
        FormVersion formVersion = formVersionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Template not found"));
        return mapToResponse(formVersion);
    }

    @Transactional
    public FormVersionResponse createTemplate(FormTemplateRequest request) {
        validateTemplateJson(request.getTemplateLayoutJson());

        if (request.getSemesterId() == null) {
            throw new RuntimeException("Semester ID is required");
        }
        Semester semester = semesterRepository.findById(request.getSemesterId())
                .orElseThrow(() -> new RuntimeException("Semester not found"));

        FormVersion formVersion = new FormVersion();
        formVersion.setFormCode(request.getFormCode());
        formVersion.setFormName(request.getFormName());
        formVersion.setSemester(semester);
        formVersion.setTemplateLayoutJson(request.getTemplateLayoutJson());
        
        FormVersionStatus targetStatus = request.getStatus() != null ? request.getStatus() : FormVersionStatus.DRAFT;
        formVersion.setStatus(targetStatus);

        String versionNo = request.getVersionNo();
        if (versionNo == null || versionNo.trim().isEmpty()) {
            List<FormVersion> existing = formVersionRepository.findByFormCodeOrderByCreatedAtDesc(request.getFormCode());
            if (!existing.isEmpty() && existing.get(0).getVersionNo() != null) {
                versionNo = incrementVersion(existing.get(0).getVersionNo());
            } else {
                versionNo = "v1.0";
            }
        }
        formVersion.setVersionNo(versionNo);

        if (formVersionRepository.existsByFormCodeAndVersionNo(request.getFormCode(), versionNo)) {
            throw new vn.edu.drl.backend.exception.BusinessException(
                    "ERR-031 / VAL-ADM07-01: Phiên bản \"" + versionNo + "\" của biểu mẫu \"" + request.getFormCode() + "\" đã tồn tại.");
        }

        if (targetStatus == FormVersionStatus.ACTIVE) {
            validateTotalScore100(formVersion);
            Optional<FormVersion> currentActive = formVersionRepository.findByFormCodeAndSemesterIdAndStatus(
                    request.getFormCode(), semester.getId(), FormVersionStatus.ACTIVE);
            currentActive.ifPresent(active -> {
                long pendingCount = scoreFormRepository.countUnfinishedByFormVersionId(active.getId());
                if (pendingCount > 0) {
                    throw new RuntimeException("409: Không thể thay thế phiên bản đang có " + pendingCount + " phiếu ĐRL chưa hoàn tất.");
                }
                active.setStatus(FormVersionStatus.INACTIVE);
                formVersionRepository.save(active);
            });
        }

        FormVersion saved = formVersionRepository.save(formVersion);
        return mapToResponse(saved);
    }

    @Transactional
    public FormVersionResponse updateTemplate(Long id, FormTemplateRequest request) {
        validateTemplateJson(request.getTemplateLayoutJson());

        FormVersion formVersion = formVersionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Template not found"));

        Semester semester = (request.getSemesterId() != null)
                ? semesterRepository.findById(request.getSemesterId()).orElse(formVersion.getSemester())
                : formVersion.getSemester();

        // BUS-ADM07-01: Sửa phiên bản ACTIVE tạo bản clone DRAFT mới, không ghi đè bản đang hiệu lực
        if (formVersion.getStatus() == FormVersionStatus.ACTIVE) {
            FormVersion clone = new FormVersion();
            clone.setFormCode(request.getFormCode() != null && !request.getFormCode().trim().isEmpty()
                    ? request.getFormCode() : formVersion.getFormCode());
            clone.setFormName(request.getFormName() != null && !request.getFormName().trim().isEmpty()
                    ? request.getFormName() : formVersion.getFormName());
            clone.setSemester(semester);
            clone.setTemplateLayoutJson(request.getTemplateLayoutJson() != null
                    ? request.getTemplateLayoutJson() : formVersion.getTemplateLayoutJson());
            clone.setStatus(FormVersionStatus.DRAFT);
            clone.setVersionNo(FieldMasterServiceImpl.incrementVersion(formVersion.getVersionNo()));
            clone.setCreatedBy(formVersion.getCreatedBy());
            return mapToResponse(formVersionRepository.save(clone));
        }

        String nextFormCode = (request.getFormCode() != null && !request.getFormCode().trim().isEmpty())
                ? request.getFormCode().trim()
                : formVersion.getFormCode();
        String nextVersionNo = (request.getVersionNo() != null && !request.getVersionNo().trim().isEmpty())
                ? request.getVersionNo().trim()
                : formVersion.getVersionNo();
        if (formVersionRepository.existsByFormCodeAndVersionNoAndIdNot(nextFormCode, nextVersionNo, id)) {
            throw new vn.edu.drl.backend.exception.BusinessException(
                    "ERR-031 / VAL-ADM07-01: Phiên bản \"" + nextVersionNo + "\" của biểu mẫu \"" + nextFormCode + "\" đã tồn tại.");
        }

        formVersion.setFormCode(nextFormCode);
        formVersion.setVersionNo(nextVersionNo);
        if (request.getFormName() != null && !request.getFormName().trim().isEmpty()) {
            formVersion.setFormName(request.getFormName());
        }
        if (semester != null) {
            formVersion.setSemester(semester);
        }
        if (request.getTemplateLayoutJson() != null) {
            formVersion.setTemplateLayoutJson(request.getTemplateLayoutJson());
        }

        return mapToResponse(formVersionRepository.save(formVersion));
    }

    @Transactional
    public FormVersionResponse activateTemplate(Long id) {
        return activateTemplate(id, null);
    }

    @Transactional
    public FormVersionResponse activateTemplate(Long id, String reason) {
        FormVersion formVersion = formVersionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phiên bản biểu mẫu"));

        if (formVersion.getStatus() == FormVersionStatus.ACTIVE) {
            return mapToResponse(formVersion);
        }

        validateTotalScore100(formVersion);

        // Deactivate current active form for same code and semester
        Optional<FormVersion> currentActive = formVersionRepository.findByFormCodeAndSemesterIdAndStatus(
                formVersion.getFormCode(), formVersion.getSemester().getId(), FormVersionStatus.ACTIVE);
        
        currentActive.ifPresent(active -> {
            long pendingCount = scoreFormRepository.countUnfinishedByFormVersionId(active.getId());
            if (pendingCount > 0) {
                throw new RuntimeException("409: Không thể thay thế phiên bản đang có " + pendingCount + " phiếu ĐRL chưa hoàn tất.");
            }
            active.setStatus(FormVersionStatus.INACTIVE);
            formVersionRepository.save(active);
        });

        formVersion.setStatus(FormVersionStatus.ACTIVE);
        return mapToResponse(formVersionRepository.save(formVersion));
    }

    private void validateTotalScore100(FormVersion formVersion) {
        String json = formVersion.getTemplateLayoutJson();
        if (json != null && !json.trim().isEmpty() && !json.trim().equals("{}")) {
            try {
                JsonNode root = objectMapper.readTree(json);
                JsonNode blocks = root.get("blocks");
                if (blocks != null && blocks.isArray() && !blocks.isEmpty()) {
                    BigDecimal jsonTotal = BigDecimal.ZERO;
                    for (JsonNode block : blocks) {
                        if (block.hasNonNull("maxScore")) {
                            jsonTotal = jsonTotal.add(new BigDecimal(block.get("maxScore").asText("0")));
                        } else if (block.has("criteria") && block.get("criteria").isArray()) {
                            for (JsonNode crit : block.get("criteria")) {
                                if (crit.hasNonNull("maxScore")) {
                                    jsonTotal = jsonTotal.add(new BigDecimal(crit.get("maxScore").asText("0")));
                                }
                            }
                        }
                    }
                    if (jsonTotal.compareTo(new BigDecimal("100")) != 0) {
                        throw new RuntimeException("ERR-040: Tổng điểm tối đa trong cấu trúc biểu mẫu phải đạt đúng 100 điểm. Hiện tại: " + jsonTotal);
                    }
                    return;
                }
            } catch (RuntimeException re) {
                throw re;
            } catch (Exception e) {
                throw new RuntimeException("ERR-040: Cấu trúc JSON biểu mẫu không hợp lệ: " + e.getMessage());
            }
        }

        List<Criteria> criteriaList = criteriaRepository.findBySemesterId(formVersion.getSemester().getId());
        BigDecimal totalScore = criteriaList.stream()
                .map(Criteria::getMaxScore)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        if (totalScore.compareTo(new BigDecimal("100")) != 0) {
            throw new RuntimeException("ERR-040: Tổng điểm tối đa của các tiêu chí trong học kỳ phải đạt đúng 100 điểm. Hiện tại: " + totalScore);
        }
    }

    @Transactional
    public FormVersionResponse deactivateTemplate(Long id, String reason) {
        FormVersion formVersion = formVersionRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy phiên bản biểu mẫu"));

        if (formVersion.getStatus() != FormVersionStatus.ACTIVE) {
            throw new RuntimeException("Chỉ có thể vô hiệu hóa phiên bản đang ở trạng thái Hiệu lực");
        }

        long pendingCount = scoreFormRepository.countUnfinishedByFormVersionId(id);
        if (pendingCount > 0) {
            throw new RuntimeException("409: Không thể vô hiệu hóa phiên bản đang có " + pendingCount + " phiếu ĐRL chưa hoàn tất.");
        }

        formVersion.setStatus(FormVersionStatus.INACTIVE);
        FormVersion saved = formVersionRepository.save(formVersion);
        return mapToResponse(saved);
    }

    private void validateTemplateJson(String json) {
        if (json == null || json.trim().isEmpty() || json.trim().equals("{}")) {
            return;
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            List<String> fieldCodes = extractFieldCodes(json);
            for (String code : fieldCodes) {
                if (code.startsWith("sign_") || code.startsWith("group_") || code.startsWith("crit_") || code.startsWith("block_")) {
                    continue;
                }
                FieldMaster field = fieldMasterRepository.findByFieldCode(code)
                        .orElseThrow(() -> new RuntimeException("ERR-042: Mã trường không tồn tại trong danh mục: " + code));
                if (!Boolean.TRUE.equals(field.getIsActive())) {
                    throw new RuntimeException("ERR-042: Mã trường chưa được kích hoạt: " + code);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Cấu hình JSON hoặc mã trường không hợp lệ: " + e.getMessage());
        }
    }

    private List<String> extractFieldCodes(String json) {
        List<String> codes = new ArrayList<>();
        Pattern pattern = Pattern.compile("\"fieldCode\"\\s*:\\s*\"([^\"]+)\"");
        Matcher matcher = pattern.matcher(json);
        while (matcher.find()) {
            codes.add(matcher.group(1));
        }
        return codes;
    }

    private String incrementVersion(String version) {
        if (version == null || !version.startsWith("v")) {
            return "v1.0";
        }
        try {
            String numPart = version.substring(1);
            String[] parts = numPart.split("\\.");
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            minor++;
            return "v" + major + "." + minor;
        } catch (Exception e) {
            return version + ".1";
        }
    }

    private FormVersionResponse mapToResponse(FormVersion formVersion) {
        FormVersionResponse response = new FormVersionResponse();
        response.setId(formVersion.getId());
        response.setFormCode(formVersion.getFormCode());
        response.setFormName(formVersion.getFormName());
        response.setVersionNo(formVersion.getVersionNo());
        if (formVersion.getSemester() != null) {
            response.setSemesterId(formVersion.getSemester().getId());
            response.setSemesterName(formVersion.getSemester().getSemesterName());
            response.setEffectiveFrom(formVersion.getSemester().getStartDate());
            response.setEffectiveTo(formVersion.getSemester().getEndDate());
        }
        response.setScope("Toàn hệ thống");
        response.setTemplateLayoutJson(formVersion.getTemplateLayoutJson());
        response.setStatus(formVersion.getStatus());
        response.setCreatedAt(formVersion.getCreatedAt());
        return response;
    }
}
