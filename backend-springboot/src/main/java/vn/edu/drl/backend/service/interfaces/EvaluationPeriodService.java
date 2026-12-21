package vn.edu.drl.backend.service.interfaces;

import vn.edu.drl.backend.Wrapper.PageWrapper;
import vn.edu.drl.backend.dto.request.EvaluationPeriodRequest;
import vn.edu.drl.backend.dto.request.ExtendDeadlineRequest;
import vn.edu.drl.backend.dto.response.EvaluationPeriodFormOptionsResponse;
import vn.edu.drl.backend.dto.response.EvaluationPeriodResponse;
import vn.edu.drl.backend.enu.EvaluationPeriodStatus;

import java.util.List;

public interface EvaluationPeriodService {
    List<EvaluationPeriodResponse> searchPeriods(String keyword, Long semesterId, EvaluationPeriodStatus status);

    PageWrapper<EvaluationPeriodResponse> searchPeriodsPaged(String keyword, Long semesterId, EvaluationPeriodStatus status, int page, int size);

    EvaluationPeriodResponse getPeriodById(Long id);

    EvaluationPeriodResponse createPeriod(Long adminUserId, EvaluationPeriodRequest request);

    EvaluationPeriodResponse updatePeriod(Long adminUserId, Long id, EvaluationPeriodRequest request);

    void deletePeriod(Long adminUserId, Long id);

    EvaluationPeriodResponse openPeriod(Long adminUserId, Long id);

    EvaluationPeriodResponse deactivatePeriod(Long adminUserId, Long id);

    EvaluationPeriodResponse activatePeriod(Long adminUserId, Long id);

    EvaluationPeriodResponse extendDeadline(Long adminUserId, Long id, ExtendDeadlineRequest request);

    EvaluationPeriodResponse closePeriod(Long adminUserId, Long id);

    EvaluationPeriodFormOptionsResponse getFormOptions();

    EvaluationPeriodResponse getActivePeriod();
}
