package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.edu.drl.backend.dao.EvaluationPeriodRepository;
import vn.edu.drl.backend.enu.EvaluationPeriodStatus;
import vn.edu.drl.backend.model.EvaluationPeriod;
import vn.edu.drl.backend.service.impl.DeadlineReminderScheduler;
import vn.edu.drl.backend.service.interfaces.WorkflowService;

import java.time.LocalDate;
import java.util.Optional;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeadlineReminderSchedulerTest {

    @Mock private EvaluationPeriodRepository evaluationPeriodRepository;
    @Mock private WorkflowService workflowService;
    @InjectMocks private DeadlineReminderScheduler scheduler;

    @Test
    void sendScheduledDeadlineReminders_triggersWhenWithin3Days() {
        when(evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO))
                .thenReturn(Optional.empty());
        scheduler.sendScheduledDeadlineReminders();
        verifyNoInteractions(workflowService);

        EvaluationPeriod active = new EvaluationPeriod();
        active.setClassDeadline(LocalDate.now().plusDays(2));
        active.setDeanDeadline(LocalDate.now().plusDays(1));
        when(evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO))
                .thenReturn(Optional.of(active));

        scheduler.sendScheduledDeadlineReminders();
        verify(workflowService).triggerClassLeaderReminders();
        verify(workflowService).triggerDeanReminders();
    }
}
