package vn.edu.drl.backend.service.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import vn.edu.drl.backend.model.FormVersion;
import vn.edu.drl.backend.model.ScoreFormDetail;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;

/**
 * Engine tính tổng điểm rèn luyện theo quy chế BR-01 (UC-STU-02):
 * - Điểm mỗi nhóm tiêu chí được chặn trần (clamped) không vượt quá group_max của nhóm.
 * - Tổng điểm toàn phiếu không vượt quá 100.
 */
@Slf4j
public final class ScoreCalculationEngine {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final BigDecimal MAX_TOTAL_SCORE = new BigDecimal("100");

    private static final Map<String, BigDecimal> DEFAULT_GROUP_CAPS = Map.of(
            "GROUP_1", new BigDecimal("20"),
            "GROUP_2", new BigDecimal("25"),
            "GROUP_3", new BigDecimal("20"),
            "GROUP_4", new BigDecimal("25"),
            "GROUP_5", new BigDecimal("10")
    );

    private ScoreCalculationEngine() {
    }

    public static BigDecimal calculateClampedTotal(
            FormVersion formVersion,
            List<ScoreFormDetail> details,
            Function<ScoreFormDetail, BigDecimal> scoreExtractor
    ) {
        String layoutJson = (formVersion != null) ? formVersion.getTemplateLayoutJson() : null;
        return calculateClampedTotal(layoutJson, details, scoreExtractor);
    }

    public static BigDecimal calculateClampedTotal(
            String templateLayoutJson,
            List<ScoreFormDetail> details,
            Function<ScoreFormDetail, BigDecimal> scoreExtractor
    ) {
        if (details == null || details.isEmpty()) {
            return BigDecimal.ZERO;
        }

        Map<String, BigDecimal> scoreByCode = new HashMap<>();
        for (ScoreFormDetail d : details) {
            if (d.getCriteria() != null && d.getCriteria().getCriteriaCode() != null) {
                BigDecimal val = scoreExtractor.apply(d);
                scoreByCode.put(d.getCriteria().getCriteriaCode(), val != null ? val : BigDecimal.ZERO);
            }
        }

        Set<String> accountedCodes = new HashSet<>();
        BigDecimal grandTotal = BigDecimal.ZERO;

        if (templateLayoutJson != null && !templateLayoutJson.trim().isEmpty()) {
            try {
                JsonNode root = OBJECT_MAPPER.readTree(templateLayoutJson);
                JsonNode groupsNode = null;
                if (root.isArray()) {
                    groupsNode = root;
                } else if (root.isObject()) {
                    if (root.has("blocks") && root.get("blocks").isArray()) {
                        groupsNode = root.get("blocks");
                    } else if (root.has("fields") && root.get("fields").isArray()) {
                        groupsNode = root.get("fields");
                    }
                }

                if (groupsNode != null && groupsNode.isArray()) {
                    for (JsonNode node : groupsNode) {
                        grandTotal = grandTotal.add(evaluateLayoutNode(node, scoreByCode, accountedCodes));
                    }
                }
            } catch (Exception e) {
                log.warn("Không thể parse templateLayoutJson khi tính điểm chặn trần, áp dụng fallback theo nhóm mặc định: {}", e.getMessage());
                accountedCodes.clear();
                grandTotal = BigDecimal.ZERO;
            }
        }

        // Fallback cho các tiêu chí chưa nằm trong templateLayoutJson (hoặc khi layout null/lỗi)
        Map<String, BigDecimal> fallbackGroupSums = new LinkedHashMap<>();
        BigDecimal ungroupedSum = BigDecimal.ZERO;

        for (ScoreFormDetail d : details) {
            if (d.getCriteria() == null) continue;
            String code = d.getCriteria().getCriteriaCode();
            if (code != null && accountedCodes.contains(code)) {
                continue;
            }
            BigDecimal val = scoreExtractor.apply(d);
            BigDecimal score = val != null ? val : BigDecimal.ZERO;

            String groupKey = resolveFallbackGroupKey(code, d.getCriteria().getCategory());
            if (groupKey != null) {
                fallbackGroupSums.merge(groupKey, score, BigDecimal::add);
            } else {
                ungroupedSum = ungroupedSum.add(score);
            }
        }

        for (Map.Entry<String, BigDecimal> entry : fallbackGroupSums.entrySet()) {
            BigDecimal cap = DEFAULT_GROUP_CAPS.get(entry.getKey());
            BigDecimal groupScore = entry.getValue();
            if (cap != null && groupScore.compareTo(cap) > 0) {
                groupScore = cap;
            }
            grandTotal = grandTotal.add(groupScore);
        }

        grandTotal = grandTotal.add(ungroupedSum);

        if (grandTotal.compareTo(MAX_TOTAL_SCORE) > 0) {
            grandTotal = MAX_TOTAL_SCORE;
        }
        if (grandTotal.compareTo(BigDecimal.ZERO) < 0) {
            grandTotal = BigDecimal.ZERO;
        }
        return grandTotal;
    }

    private static BigDecimal evaluateLayoutNode(
            JsonNode node,
            Map<String, BigDecimal> scoreByCode,
            Set<String> accountedCodes
    ) {
        if (node == null || !node.isObject()) {
            return BigDecimal.ZERO;
        }

        if (node.has("children") && node.get("children").isArray() && !node.get("children").isEmpty()) {
            BigDecimal rawGroupSum = BigDecimal.ZERO;
            for (JsonNode child : node.get("children")) {
                rawGroupSum = rawGroupSum.add(evaluateLayoutNode(child, scoreByCode, accountedCodes));
            }

            String calcMode = node.has("calculationMode") ? node.get("calculationMode").asText("CLAMPED_SUM") : "CLAMPED_SUM";
            if (!"RAW_SUM".equalsIgnoreCase(calcMode) && node.has("maxScore") && !node.get("maxScore").isNull()) {
                BigDecimal groupMax = new BigDecimal(node.get("maxScore").asText("0"));
                if (groupMax.compareTo(BigDecimal.ZERO) > 0 && rawGroupSum.compareTo(groupMax) > 0) {
                    rawGroupSum = groupMax;
                }
            }
            return rawGroupSum;
        }

        String fieldCode = extractFieldCode(node);
        if (fieldCode != null && scoreByCode.containsKey(fieldCode) && !accountedCodes.contains(fieldCode)) {
            accountedCodes.add(fieldCode);
            return scoreByCode.get(fieldCode);
        }
        return BigDecimal.ZERO;
    }

    private static String extractFieldCode(JsonNode node) {
        if (node.has("fieldCode") && !node.get("fieldCode").isNull()) {
            return node.get("fieldCode").asText();
        }
        if (node.has("criteriaCode") && !node.get("criteriaCode").isNull()) {
            return node.get("criteriaCode").asText();
        }
        if (node.has("code") && !node.get("code").isNull()) {
            return node.get("code").asText();
        }
        return null;
    }

    private static String resolveFallbackGroupKey(String criteriaCode, String category) {
        if (criteriaCode != null) {
            if (criteriaCode.startsWith("score_1_")) return "GROUP_1";
            if (criteriaCode.startsWith("score_2_")) return "GROUP_2";
            if (criteriaCode.startsWith("score_3_")) return "GROUP_3";
            if (criteriaCode.startsWith("score_4_")) return "GROUP_4";
            if (criteriaCode.startsWith("score_5_")) return "GROUP_5";
        }
        if (category != null) {
            String lower = category.toLowerCase(Locale.ROOT);
            if (lower.contains("học tập") || lower.contains("nckh")) return "GROUP_1";
            if (lower.contains("nội quy") || lower.contains("quy chế")) return "GROUP_2";
            if (lower.contains("chính trị") || lower.contains("xã hội")) return "GROUP_3";
            if (lower.contains("công dân") || lower.contains("cộng đồng")) return "GROUP_4";
            if (lower.contains("đoàn thể") || lower.contains("công tác lớp")) return "GROUP_5";
        }
        return null;
    }
}
