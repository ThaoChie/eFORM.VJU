package vn.edu.drl.backend.service.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import vn.edu.drl.backend.model.ScoreFormDetail;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shared DRL scoring utility implementing BR-01 (clamped group sums and 100-point cap).
 */
public final class ScoreCalculationUtils {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private ScoreCalculationUtils() {}

    /**
     * Calculates total score using group max clamping from templateLayoutJson.
     */
    public static BigDecimal calculateClampedTotal(
            String templateLayoutJson,
            List<ScoreFormDetail> details,
            boolean useClassScore) {
        if (details == null || details.isEmpty()) {
            return BigDecimal.ZERO;
        }

        Map<String, BigDecimal> scoreByCode = new HashMap<>();
        for (ScoreFormDetail d : details) {
            if (d.getCriteria() == null || d.getCriteria().getCriteriaCode() == null) continue;
            BigDecimal score = useClassScore
                    ? (d.getClassScore() != null ? d.getClassScore() : (d.getStudentScore() != null ? d.getStudentScore() : BigDecimal.ZERO))
                    : (d.getStudentScore() != null ? d.getStudentScore() : BigDecimal.ZERO);
            scoreByCode.put(d.getCriteria().getCriteriaCode(), score);
        }

        if (templateLayoutJson == null || templateLayoutJson.trim().isEmpty()) {
            return sumUnclamped(scoreByCode.values());
        }

        try {
            JsonNode root = OBJECT_MAPPER.readTree(templateLayoutJson);
            JsonNode blocks = root.isArray() ? root : root.path("blocks");
            if (!blocks.isArray() || blocks.isEmpty()) {
                return sumUnclamped(scoreByCode.values());
            }

            BigDecimal grandTotal = BigDecimal.ZERO;
            Set<String> countedCodes = new HashSet<>();

            for (JsonNode group : blocks) {
                JsonNode children = group.path("children");
                if (!children.isArray()) continue;

                BigDecimal groupSum = BigDecimal.ZERO;
                for (JsonNode child : children) {
                    String code = child.path("fieldCode").asText(null);
                    if (code != null && scoreByCode.containsKey(code)) {
                        groupSum = groupSum.add(scoreByCode.get(code));
                        countedCodes.add(code);
                    }
                }

                if (group.has("maxScore") && !group.get("maxScore").isNull()) {
                    BigDecimal groupMax = new BigDecimal(group.get("maxScore").asText("100"));
                    if (groupSum.compareTo(groupMax) > 0) {
                        groupSum = groupMax;
                    }
                }
                grandTotal = grandTotal.add(groupSum);
            }

            // Include any extra details not present in template blocks
            for (Map.Entry<String, BigDecimal> entry : scoreByCode.entrySet()) {
                if (!countedCodes.contains(entry.getKey())) {
                    grandTotal = grandTotal.add(entry.getValue());
                }
            }
            return grandTotal;
        } catch (Exception ignored) {
            return sumUnclamped(scoreByCode.values());
        }
    }

    private static BigDecimal sumUnclamped(Iterable<BigDecimal> scores) {
        BigDecimal total = BigDecimal.ZERO;
        for (BigDecimal s : scores) {
            if (s != null) total = total.add(s);
        }
        return total;
    }
}
