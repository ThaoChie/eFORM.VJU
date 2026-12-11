package vn.edu.drl.backend.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.edu.drl.backend.dao.EvaluationPeriodRepository;
import vn.edu.drl.backend.enu.EvaluationPeriodStatus;
import vn.edu.drl.backend.model.EvaluationPeriod;
import vn.edu.drl.backend.service.interfaces.WorkflowService;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class DeadlineReminderScheduler {

    private final EvaluationPeriodRepository evaluationPeriodRepository;
    private final WorkflowService workflowService;

    /**
     * EML-07: Tự động kiểm tra hạn chót thẩm định cấp Lớp (classDeadline) và duyệt cấp Khoa (deanDeadline)
     * mỗi ngày lúc 08:00 sáng; gửi nhắc nhở khi còn <= 3 ngày và kỳ đang mở (DANG_MO).
     */
    @Scheduled(cron = "0 0 8 * * *")
    public void sendScheduledDeadlineReminders() {
        EvaluationPeriod active = evaluationPeriodRepository
                .findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO)
                .orElse(null);
        if (active == null) {
            return;
        }
        LocalDate today = LocalDate.now();
        if (active.getClassDeadline() != null) {
            long daysToClass = ChronoUnit.DAYS.between(today, active.getClassDeadline());
            if (daysToClass >= 0 && daysToClass <= 3) {
                log.info("[EML-07] Gửi nhắc hạn thẩm định cấp Lớp (còn {} ngày)", daysToClass);
                workflowService.triggerClassLeaderReminders();
            }
        }
        LocalDate deanDeadline = active.getDeanDeadline();
        if (deanDeadline != null) {
            long daysToDean = ChronoUnit.DAYS.between(today, deanDeadline);
            if (daysToDean >= 0 && daysToDean <= 3) {
                log.info("[EML-07] Gửi nhắc hạn duyệt cấp Khoa (còn {} ngày)", daysToDean);
                workflowService.triggerDeanReminders();
            }
        }
    }
}
