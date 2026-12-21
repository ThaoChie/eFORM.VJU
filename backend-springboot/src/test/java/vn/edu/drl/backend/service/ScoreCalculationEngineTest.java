package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import vn.edu.drl.backend.model.Criteria;
import vn.edu.drl.backend.model.FormVersion;
import vn.edu.drl.backend.model.ScoreFormDetail;
import vn.edu.drl.backend.service.engine.ScoreCalculationEngine;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoreCalculationEngineTest {

    private ScoreFormDetail detail(String code, String category, double score) {
        Criteria c = new Criteria();
        c.setCriteriaCode(code);
        c.setCategory(category);
        c.setMaxScore(new BigDecimal("15"));
        ScoreFormDetail d = new ScoreFormDetail();
        d.setCriteria(c);
        d.setStudentScore(BigDecimal.valueOf(score));
        return d;
    }

    @Test
    void testGroupClampingWithTemplateLayoutJson() {
        String layoutJson = """
                [
                  {
                    "id": "group_1",
                    "type": "CRITERIA_GROUP",
                    "maxScore": 20,
                    "calculationMode": "CLAMPED_SUM",
                    "children": [
                      {"fieldCode": "score_1_1", "maxScore": 5},
                      {"fieldCode": "score_1_2", "maxScore": 5},
                      {"fieldCode": "score_1_3", "maxScore": 5},
                      {"fieldCode": "score_1_4", "maxScore": 5},
                      {"fieldCode": "score_1_5", "maxScore": 8}
                    ]
                  },
                  {
                    "id": "group_2",
                    "type": "CRITERIA_GROUP",
                    "maxScore": 25,
                    "calculationMode": "CLAMPED_SUM",
                    "children": [
                      {"fieldCode": "score_2_1", "maxScore": 15},
                      {"fieldCode": "score_2_2", "maxScore": 10}
                    ]
                  }
                ]
                """;
        FormVersion fv = new FormVersion();
        fv.setTemplateLayoutJson(layoutJson);

        // Nhóm 1 tổng thô = 5 + 5 + 5 + 5 + 8 = 28 > trần 20 -> chặn về 20
        // Nhóm 2 tổng thô = 15 + 5 = 20 <= trần 25 -> giữ 20
        // Tổng phiếu = 20 + 20 = 40
        List<ScoreFormDetail> details = List.of(
                detail("score_1_1", "Học tập & NCKH", 5),
                detail("score_1_2", "Học tập & NCKH", 5),
                detail("score_1_3", "Học tập & NCKH", 5),
                detail("score_1_4", "Học tập & NCKH", 5),
                detail("score_1_5", "Học tập & NCKH", 8),
                detail("score_2_1", "Nội quy & Quy chế", 15),
                detail("score_2_2", "Nội quy & Quy chế", 5)
        );

        BigDecimal total = ScoreCalculationEngine.calculateClampedTotal(
                fv,
                details,
                ScoreFormDetail::getStudentScore
        );

        assertEquals(0, new BigDecimal("40").compareTo(total));
    }

    @Test
    void testFallbackGroupClampingAndMax100Cap() {
        // Khi không có templateLayoutJson: Nhóm 1 thô = 25 -> chặn 20; Nhóm 2..5 đạt trần 25+20+25+10 = 80
        // Tổng = 20 + 80 = 100
        List<ScoreFormDetail> details = List.of(
                detail("score_1_1", "Học tập & NCKH", 10),
                detail("score_1_2", "Học tập & NCKH", 15),
                detail("score_2_1", "Nội quy & Quy chế", 25),
                detail("score_3_1", "Chính trị - Xã hội", 20),
                detail("score_4_1", "Công dân & Cộng đồng", 25),
                detail("score_5_1", "Công tác đoàn thể", 10)
        );

        BigDecimal total = ScoreCalculationEngine.calculateClampedTotal(
                (FormVersion) null,
                details,
                ScoreFormDetail::getStudentScore
        );

        assertEquals(0, new BigDecimal("100").compareTo(total));
    }
}
