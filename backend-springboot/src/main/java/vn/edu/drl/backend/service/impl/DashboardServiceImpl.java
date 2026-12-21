package vn.edu.drl.backend.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.drl.backend.dao.*;
import vn.edu.drl.backend.dto.response.dashboard.*;
import vn.edu.drl.backend.enu.EvaluationPeriodStatus;
import vn.edu.drl.backend.enu.FormVersionStatus;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.enu.ScoreFormStatus;
import vn.edu.drl.backend.model.*;
import vn.edu.drl.backend.service.interfaces.DashboardService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final ClassRepository classRepository;
    private final SemesterRepository semesterRepository;
    private final FormVersionRepository formVersionRepository;
    private final ScoreFormRepository scoreFormRepository;
    private final NotificationRepository notificationRepository;
    private final EvaluationPeriodRepository evaluationPeriodRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private FieldMasterRepository fieldMasterRepository;

    private static final List<Role> STUDENT_ROLES = List.of(Role.STUDENT, Role.CLASS_LEADER);

    @Override
    @Transactional(readOnly = true)
    public AdminDashboardResponse getAdminDashboard() {
        long totalStudents = userRepository.countByRoleInAndStatus(STUDENT_ROLES, 1);
        long completedForms = scoreFormRepository.countByStatus(ScoreFormStatus.DEAN_APPROVED);
        long pendingForms = scoreFormRepository.countByStatusIn(List.of(ScoreFormStatus.SUBMITTED, ScoreFormStatus.CLASS_APPROVED));
        long pendingFormVersions = formVersionRepository.findByStatus(FormVersionStatus.DRAFT).size();
        long pendingFieldCodes = fieldMasterRepository != null
                ? fieldMasterRepository.findAll().stream().filter(f -> Boolean.FALSE.equals(f.getIsActive())).count()
                : 0L;
        long pendingApprovals = pendingForms + pendingFormVersions + pendingFieldCodes;
        double rawRate = totalStudents > 0 ? Math.round((completedForms * 100.0 / totalStudents) * 10.0) / 10.0 : 0.0;
        double completionRate = Math.min(100.0, rawRate);

        List<ClassEntity> allClasses = classRepository.findAll();
        List<Department> allDepts = departmentRepository.findAll();

        // 1. Tối ưu: Lấy danh sách cán bộ đang hoạt động một lần duy nhất (In-Memory Lookup)
        List<User> officeHolders = userRepository.findByRoleIn(List.of(Role.CLASS_LEADER, Role.DEAN)).stream()
                .filter(u -> (u.getStatus() == null || u.getStatus() != 0) && !Boolean.FALSE.equals(u.getIsActive()))
                .toList();
        Set<Long> classesWithDeputy = new HashSet<>();
        Set<Long> classesWithLeader = new HashSet<>();
        Set<Long> deptsWithDean = new HashSet<>();
        long withoutSig = 0;

        for (User u : officeHolders) {
            if (u.getSignatureSpecimenUrl() == null || u.getSignatureSpecimenUrl().trim().isEmpty()) {
                withoutSig++;
            }
            if (u.getRole() == Role.CLASS_LEADER && u.getClassEntity() != null) {
                if ("Lớp phó".equalsIgnoreCase(u.getPositionTitle())) {
                    classesWithDeputy.add(u.getClassEntity().getId());
                } else {
                    classesWithLeader.add(u.getClassEntity().getId());
                }
            } else if (u.getRole() == Role.DEAN && u.getDepartment() != null) {
                deptsWithDean.add(u.getDepartment().getId());
            }
        }

        // Warnings calculation (Hoàn toàn chạy In-Memory, 0 query)
        List<String> warnings = new ArrayList<>();
        for (ClassEntity c : allClasses) {
            if (c.getStatus() != null && c.getStatus() == 0) continue;
            if (!classesWithDeputy.contains(c.getId())) {
                warnings.add("Lớp " + c.getClassCode() + " chưa có Lớp phó");
            }
            if (!classesWithLeader.contains(c.getId())) {
                warnings.add("Lớp " + c.getClassCode() + " chưa có Lớp trưởng");
            }
        }

        for (Department d : allDepts) {
            if (d.getStatus() != null && d.getStatus() == 0) continue;
            if (!deptsWithDean.contains(d.getId())) {
                warnings.add("Khoa " + d.getDeptName() + " chưa chỉ định Trưởng khoa");
            }
        }

        if (withoutSig > 0) {
            warnings.add(withoutSig + " người dùng giữ chức vụ nhưng chưa có chữ ký");
        }

        // 2. Tối ưu: GROUP BY đếm số sinh viên theo khoa (1 query thay vì N queries)
        Map<Long, Long> studentsByDeptMap = new HashMap<>();
        List<Object[]> studentCounts = userRepository.countStudentsByDepartmentGrouped(STUDENT_ROLES);
        for (Object[] row : studentCounts) {
            Long deptId = ((Number) row[0]).longValue();
            Long count = ((Number) row[1]).longValue();
            studentsByDeptMap.put(deptId, count);
        }

        // 3. Tối ưu: GROUP BY đếm trạng thái phiếu theo khoa (1 query thay vì N queries)
        Map<Long, Long> completedFormsByDeptMap = new HashMap<>();
        List<Object[]> formCounts = scoreFormRepository.countFormsByDepartmentAndStatusGrouped();
        for (Object[] row : formCounts) {
            Long deptId = ((Number) row[0]).longValue();
            ScoreFormStatus status = (ScoreFormStatus) row[1];
            Long count = ((Number) row[2]).longValue();
            if (status == ScoreFormStatus.DEAN_APPROVED) {
                completedFormsByDeptMap.put(deptId, count);
            }
        }

        // Department Progress
        List<AdminDashboardResponse.DepartmentProgressDto> deptProgressList = new ArrayList<>();
        for (Department d : allDepts) {
            if (d.getStatus() != null && d.getStatus() == 0) continue;
            long dStudents = studentsByDeptMap.getOrDefault(d.getId(), 0L);
            long dCompleted = completedFormsByDeptMap.getOrDefault(d.getId(), 0L);
            double pct = dStudents > 0 ? Math.round((dCompleted * 100.0 / dStudents) * 10.0) / 10.0 : 0.0;
            deptProgressList.add(AdminDashboardResponse.DepartmentProgressDto.builder()
                    .departmentId(d.getId())
                    .departmentName(d.getDeptName())
                    .totalStudents(dStudents)
                    .completedCount(dCompleted)
                    .progressPercent(pct)
                    .build());
        }

        return AdminDashboardResponse.builder()
                .totalStudents(totalStudents)
                .pendingApprovals(pendingApprovals)
                .completedForms(completedForms)
                .completionRate(completionRate)
                .warnings(warnings)
                .departmentProgress(deptProgressList)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public DeanDashboardResponse getDeanDashboard(Long userId) {
        User user = userRepository.findById(userId).orElse(null);
        Department dept = user != null ? user.getDepartment() : null;
        if (dept == null) {
            List<Department> depts = departmentRepository.findAll();
            dept = depts.isEmpty() ? null : depts.get(0);
        }

        Long deptId = dept != null ? dept.getId() : 1L;
        String deptName = dept != null ? dept.getDeptName() : "Khoa đào tạo";

        Semester activeSemester = semesterRepository.findByIsActiveTrue().orElse(null);
        String semName = activeSemester != null ? activeSemester.getSemesterName() + ", năm học " + activeSemester.getAcademicYear() : "Năm học 2026-2027";

        long totalStudents = userRepository.countByDepartmentIdAndRoleIn(deptId, STUDENT_ROLES);
        long pendingForms = scoreFormRepository.countByStatusAndStudentDepartmentId(ScoreFormStatus.CLASS_APPROVED, deptId);
        long completedForms = scoreFormRepository.countByStatusAndStudentDepartmentId(ScoreFormStatus.DEAN_APPROVED, deptId);

        List<ScoreForm> readyForms = scoreFormRepository.findByStudentDepartmentIdAndStatusWithStudentAndClass(deptId, ScoreFormStatus.CLASS_APPROVED);
        long pendingBatches = readyForms.stream()
                .map(f -> f.getStudent() != null && f.getStudent().getClassEntity() != null ? f.getStudent().getClassEntity().getId() : null)
                .filter(Objects::nonNull)
                .distinct()
                .count();

        // Class Progress: Tối ưu hoá truy vấn GROUP BY thay vì lặp qua từng lớp
        Map<Long, Long> studentsByClassMap = new HashMap<>();
        for (Object[] row : userRepository.countStudentsByClassGrouped(STUDENT_ROLES)) {
            Long cId = ((Number) row[0]).longValue();
            Long cnt = ((Number) row[1]).longValue();
            studentsByClassMap.put(cId, cnt);
        }

        Map<Long, Long> completedByClassMap = new HashMap<>();
        for (Object[] row : scoreFormRepository.countFormsByClassAndStatusGrouped()) {
            Long cId = ((Number) row[0]).longValue();
            ScoreFormStatus status = (ScoreFormStatus) row[1];
            Long cnt = ((Number) row[2]).longValue();
            if (status == ScoreFormStatus.DEAN_APPROVED) {
                completedByClassMap.put(cId, cnt);
            }
        }

        List<ClassEntity> deptClasses = classRepository.findByDepartmentId(deptId);
        List<DeanDashboardResponse.ClassProgressDto> classProgressList = new ArrayList<>();
        for (ClassEntity c : deptClasses) {
            long cStudents = studentsByClassMap.getOrDefault(c.getId(), 0L);
            long cCompleted = completedByClassMap.getOrDefault(c.getId(), 0L);
            double pct = cStudents > 0 ? Math.round((cCompleted * 100.0 / cStudents) * 10.0) / 10.0 : 0.0;
            classProgressList.add(DeanDashboardResponse.ClassProgressDto.builder()
                    .classId(c.getId())
                    .classCode(c.getClassCode())
                    .className(c.getClassName())
                    .totalStudents(cStudents)
                    .completedCount(cCompleted)
                    .progressPercent(pct)
                    .slow(pct < 60.0)
                    .build());
        }

        // Warning Students: Tối ưu với JOIN FETCH student & classEntity
        List<ScoreForm> deptForms = scoreFormRepository.findByStudentDepartmentIdWithStudentAndClass(deptId);
        List<DeanDashboardResponse.WarningStudentDto> warningStudents = new ArrayList<>();
        for (ScoreForm sf : deptForms) {
            BigDecimal score = sf.getFinalTotal() != null ? sf.getFinalTotal() : sf.getClassTotal();
            boolean isLow = score != null && score.doubleValue() < 50.0;
            boolean isRejected = sf.getStatus() == ScoreFormStatus.REJECTED;
            if (isLow || isRejected) {
                User st = sf.getStudent();
                warningStudents.add(DeanDashboardResponse.WarningStudentDto.builder()
                        .id(sf.getId())
                        .name(st != null ? st.getFullName() : "Sinh viên")
                        .code(st != null ? st.getUserCode() : "")
                        .className(st != null && st.getClassEntity() != null ? st.getClassEntity().getClassCode() : "")
                        .score(score != null ? score.doubleValue() : null)
                        .ranking(sf.getRanking() != null ? sf.getRanking() : (isLow ? "Yếu" : "Chưa xếp loại"))
                        .status(sf.getStatus().name())
                        .reason(sf.getRejectReason())
                        .build());
            }
        }

        return DeanDashboardResponse.builder()
                .departmentId(deptId)
                .departmentName(deptName)
                .semesterName(semName)
                .totalStudents(totalStudents)
                .pendingForms(pendingForms)
                .pendingBatches(pendingBatches)
                .completedForms(completedForms)
                .classesProgress(classProgressList)
                .warningStudents(warningStudents)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ClassLeaderDashboardResponse getClassLeaderDashboard(Long userId) {
        User user = userRepository.findById(userId).orElse(null);
        ClassEntity cEntity = user != null ? user.getClassEntity() : null;
        if (cEntity == null) {
            throw new org.springframework.security.access.AccessDeniedException("403 FORBIDDEN_SCOPE: Tài khoản cán bộ lớp chưa được gán lớp quản lý");
        }

        Long classId = cEntity.getId();
        String classCode = cEntity.getClassCode();
        String className = cEntity.getClassName();

        Semester activeSemester = semesterRepository.findByIsActiveTrue().orElse(null);
        String semName = activeSemester != null ? activeSemester.getSemesterName() + ", năm học " + activeSemester.getAcademicYear() : "Học kỳ 1, năm học 2026-2027";

        List<User> students = userRepository.findByClassEntityIdOrderByUserCodeAsc(classId);
        long totalStudents = students.size();

        List<ScoreForm> classForms = scoreFormRepository.findByStudentClassEntityIdWithStudentAndClass(classId);
        Map<Long, ScoreForm> formMap = new HashMap<>();
        for (ScoreForm sf : classForms) {
            if (sf.getStudent() != null) {
                formMap.put(sf.getStudent().getId(), sf);
            }
        }

        long notSubmitted = 0;
        long waitingClass = 0;
        long waitingDean = 0;
        long completed = 0;
        long rejected = 0;

        double scoreSum = 0;
        int scoreCount = 0;

        long xs = 0, tot = 0, kha = 0, tb = 0, yeu = 0, kem = 0;

        List<ClassLeaderDashboardResponse.StudentRowDto> studentRows = new ArrayList<>();
        for (User st : students) {
            ScoreForm sf = formMap.get(st.getId());
            String vnStatus = "Chưa nộp";
            Double sc = null;
            String rank = "—";

            if (sf == null) {
                notSubmitted++;
            } else {
                switch (sf.getStatus()) {
                    case DRAFT -> {
                        vnStatus = "Soạn thảo";
                        notSubmitted++;
                    }
                    case SUBMITTED -> {
                        vnStatus = "Chờ lớp duyệt";
                        waitingClass++;
                    }
                    case CLASS_APPROVED -> {
                        vnStatus = "Chờ khoa duyệt";
                        waitingDean++;
                    }
                    case DEAN_APPROVED -> {
                        vnStatus = "Hoàn tất";
                        completed++;
                    }
                    case REJECTED -> {
                        vnStatus = "Đã chuyển trả";
                        rejected++;
                    }
                }

                BigDecimal val = sf.getFinalTotal() != null ? sf.getFinalTotal() : sf.getClassTotal();
                if (val != null) {
                    sc = val.doubleValue();
                    scoreSum += sc;
                    scoreCount++;

                    if (sc >= 90) { rank = "Xuất sắc"; xs++; }
                    else if (sc >= 80) { rank = "Tốt"; tot++; }
                    else if (sc >= 65) { rank = "Khá"; kha++; }
                    else if (sc >= 50) { rank = "Trung bình"; tb++; }
                    else if (sc >= 35) { rank = "Yếu"; yeu++; }
                    else { rank = "Kém"; kem++; }
                } else if (sf.getRanking() != null) {
                    rank = sf.getRanking();
                }
            }

            String cohort = cEntity.getAcademicCohort() != null ? cEntity.getAcademicCohort() : st.getAcademicCohort();
            String deptName = cEntity.getDepartment() != null ? cEntity.getDepartment().getDeptName()
                    : (st.getDepartment() != null ? st.getDepartment().getDeptName() : null);

            studentRows.add(ClassLeaderDashboardResponse.StudentRowDto.builder()
                    .id(st.getId())
                    .formId(sf != null ? sf.getId() : null)
                    .name(st.getFullName())
                    .code(st.getUserCode())
                    .className(classCode)
                    .academicCohort(cohort)
                    .departmentName(deptName)
                    .score(sc)
                    .rank(rank)
                    .status(vnStatus)
                    .pdfFileUrl(sf != null ? sf.getPdfFileUrl() : null)
                    .build());
        }

        double avgScore = scoreCount > 0 ? Math.round((scoreSum / scoreCount) * 10.0) / 10.0 : 0.0;

        long gradedTotal = scoreCount > 0 ? scoreCount : 1L;
        List<ClassLeaderDashboardResponse.RankingDistributionDto> rankingDist = List.of(
                new ClassLeaderDashboardResponse.RankingDistributionDto("XS", xs, Math.round(xs * 100.0 / gradedTotal)),
                new ClassLeaderDashboardResponse.RankingDistributionDto("Tốt", tot, Math.round(tot * 100.0 / gradedTotal)),
                new ClassLeaderDashboardResponse.RankingDistributionDto("Khá", kha, Math.round(kha * 100.0 / gradedTotal)),
                new ClassLeaderDashboardResponse.RankingDistributionDto("TB", tb, Math.round(tb * 100.0 / gradedTotal)),
                new ClassLeaderDashboardResponse.RankingDistributionDto("Yếu", yeu, Math.round(yeu * 100.0 / gradedTotal)),
                new ClassLeaderDashboardResponse.RankingDistributionDto("Kém", kem, Math.round(kem * 100.0 / gradedTotal))
        );

        return ClassLeaderDashboardResponse.builder()
                .classId(classId)
                .classCode(classCode)
                .className(className)
                .semesterName(semName)
                .totalStudents(totalStudents)
                .completedCount(completed)
                .pendingCount(waitingClass + waitingDean)
                .averageScore(avgScore)
                .progressBreakdown(new ClassLeaderDashboardResponse.ProgressBreakdownDto(notSubmitted, waitingClass, waitingDean, completed, rejected))
                .rankingDistribution(rankingDist)
                .students(studentRows)
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public StudentDashboardResponse getStudentDashboard(Long userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new RuntimeException("NOT_FOUND"));
        boolean hasSig = user.getSignatureSpecimenUrl() != null && !user.getSignatureSpecimenUrl().trim().isEmpty();
        boolean isLeader = user.getRole() == Role.CLASS_LEADER;
        long pendingReviews = 0;
        if (isLeader && user.getClassEntity() != null) {
            boolean isDeputy = user.getPositionTitle() != null && user.getPositionTitle().toLowerCase().contains("lớp phó");
            List<ScoreForm> submitted = scoreFormRepository.findByStudentClassEntityIdAndStatus(
                    user.getClassEntity().getId(), ScoreFormStatus.SUBMITTED);
            pendingReviews = submitted.stream()
                    .filter(sf -> sf.getStudent() == null || !userId.equals(sf.getStudent().getId()))
                    .filter(sf -> isDeputy || sf.getStudent() == null || sf.getStudent().getRole() != Role.CLASS_LEADER
                            || sf.getStudent().getPositionTitle() == null
                            || !sf.getStudent().getPositionTitle().toLowerCase().contains("lớp trưởng"))
                    .count();
        }

        EvaluationPeriod activePeriod = evaluationPeriodRepository.findFirstByStatusOrderByCreatedAtDesc(EvaluationPeriodStatus.DANG_MO).orElse(null);
        EvaluationPeriod displayPeriod = activePeriod != null ? activePeriod : evaluationPeriodRepository.findTopByOrderByCreatedAtDesc().orElse(null);
        Semester semester = displayPeriod != null ? displayPeriod.getSemester() : null;
        LocalDate today = LocalDate.now();

        StudentDashboardResponse.SemesterInfoDto semDto = null;
        String fvName = null;
        boolean canCompose = false;
        String periodNotice = null;

        if (activePeriod != null) {
            LocalDate deadline = activePeriod.getStudentDeadline() != null ? activePeriod.getStudentDeadline() : activePeriod.getSubmissionDeadline();
            long remDays = (deadline != null) ? Math.max(0, ChronoUnit.DAYS.between(today, deadline)) : 0;
            String deadlineStr = (deadline != null) ? deadline.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) : "";
            boolean isExpired = deadline != null && today.isAfter(deadline);
            boolean isLocked = Boolean.TRUE.equals(activePeriod.getIsLocked());

            canCompose = !isExpired && !isLocked;
            if (isLocked) {
                periodNotice = "Kỳ đánh giá điểm rèn luyện đã khóa sổ. Cổng tự đánh giá đã đóng.";
            } else if (isExpired) {
                periodNotice = "Đã hết thời hạn sinh viên tự đánh giá (" + deadlineStr + "). Cổng tự đánh giá đã đóng.";
            }

            semDto = StudentDashboardResponse.SemesterInfoDto.builder()
                    .id(semester != null ? semester.getId() : null)
                    .periodId(activePeriod.getId())
                    .periodStatus(activePeriod.getStatus().name())
                    .name(semester != null ? semester.getSemesterName() : "Học kỳ")
                    .academicYear(semester != null ? semester.getAcademicYear() : "")
                    .deadline(deadlineStr)
                    .remainingDays(remDays)
                    .isExpired(isExpired)
                    .isLocked(isLocked)
                    .notice(periodNotice)
                    .build();

            if (activePeriod.getFormVersion() != null) {
                fvName = activePeriod.getFormVersion().getFormName() + " (" + activePeriod.getFormVersion().getVersionNo() + ")";
            }
        } else if (displayPeriod != null) {
            LocalDate deadline = displayPeriod.getStudentDeadline() != null ? displayPeriod.getStudentDeadline() : displayPeriod.getSubmissionDeadline();
            String deadlineStr = (deadline != null) ? deadline.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) : "";

            if (displayPeriod.getStatus() == EvaluationPeriodStatus.DA_DONG) {
                periodNotice = "Kỳ đánh giá điểm rèn luyện gần nhất đã khóa sổ. Cổng tự đánh giá hiện đang đóng.";
            } else if (displayPeriod.getStatus() == EvaluationPeriodStatus.VO_HIEU_HOA) {
                periodNotice = "Kỳ đánh giá điểm rèn luyện hiện đang tạm dừng hoặc bị vô hiệu hóa.";
            } else if (displayPeriod.getStatus() == EvaluationPeriodStatus.CHUA_MO) {
                periodNotice = "Kỳ đánh giá điểm rèn luyện cho học kỳ mới chưa được mở cổng tự đánh giá.";
            }

            semDto = StudentDashboardResponse.SemesterInfoDto.builder()
                    .id(semester != null ? semester.getId() : null)
                    .periodId(displayPeriod.getId())
                    .periodStatus(displayPeriod.getStatus().name())
                    .name(semester != null ? semester.getSemesterName() : "Học kỳ")
                    .academicYear(semester != null ? semester.getAcademicYear() : "")
                    .deadline(deadlineStr)
                    .remainingDays(0)
                    .isExpired(true)
                    .isLocked(true)
                    .notice(periodNotice)
                    .build();

            if (displayPeriod.getFormVersion() != null) {
                fvName = displayPeriod.getFormVersion().getFormName() + " (" + displayPeriod.getFormVersion().getVersionNo() + ")";
            }
        }

        // Student's score form: ưu tiên tìm theo học kỳ đang mở, nếu không có thì tìm theo học kỳ gần nhất hoặc phiếu mới nhất
        Optional<ScoreForm> sfOpt = Optional.empty();
        if (activePeriod != null && activePeriod.getSemester() != null) {
            sfOpt = scoreFormRepository.findByStudentIdAndSemesterId(userId, activePeriod.getSemester().getId());
        } else if (semester != null) {
            sfOpt = scoreFormRepository.findByStudentIdAndSemesterId(userId, semester.getId());
        }
        if (sfOpt.isEmpty()) {
            sfOpt = scoreFormRepository.findTopByStudentIdOrderByCreatedAtDesc(userId);
        }

        StudentDashboardResponse.MyFormDto myFormDto = null;
        if (sfOpt.isPresent()) {
            myFormDto = new StudentDashboardResponse.MyFormDto();
            ScoreForm sf = sfOpt.get();
            myFormDto.setFormId(sf.getId());
            BigDecimal sc = sf.getFinalTotal() != null ? sf.getFinalTotal() : (sf.getClassTotal() != null ? sf.getClassTotal() : sf.getStudentTotal());
            myFormDto.setScore(sc != null ? sc.doubleValue() : null);
            myFormDto.setRanking(sf.getRanking());

            switch (sf.getStatus()) {
                case DRAFT -> {
                    myFormDto.setStatus("Soạn thảo");
                    myFormDto.setCurrentStep(0);
                }
                case SUBMITTED -> {
                    myFormDto.setStatus("Chờ lớp duyệt");
                    myFormDto.setCurrentStep(1);
                }
                case CLASS_APPROVED -> {
                    myFormDto.setStatus("Chờ khoa duyệt");
                    myFormDto.setCurrentStep(2);
                }
                case DEAN_APPROVED -> {
                    myFormDto.setStatus("Hoàn tất");
                    myFormDto.setCurrentStep(3);
                }
                case REJECTED -> {
                    myFormDto.setStatus("Đã chuyển trả");
                    myFormDto.setCurrentStep(0);
                }
            }
        }

        // Recent Notifications (lấy tối đa 20 để hỗ trợ lọc Chưa đọc / Tất cả tối đa 10 mục)
        List<Notification> notifs = notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(0, 20)).getContent();
        List<StudentDashboardResponse.NotificationDto> notifDtos = notifs.stream()
                .map(n -> StudentDashboardResponse.NotificationDto.builder()
                        .id(n.getId())
                        .title(n.getTitle())
                        .content(n.getContent())
                        .text(n.getTitle() != null ? n.getTitle() + ": " + n.getContent() : n.getContent())
                        .time(n.getCreatedAt() != null ? n.getCreatedAt().toString() : "Vừa xong")
                        .linkUrl(n.getLinkUrl())
                        .read(Boolean.TRUE.equals(n.getIsRead()))
                        .build())
                .collect(Collectors.toList());

        return StudentDashboardResponse.builder()
                .studentName(user.getFullName())
                .hasSignature(hasSig)
                .isLeader(isLeader)
                .pendingLeaderReviews(pendingReviews)
                .canCompose(canCompose)
                .periodNotice(periodNotice)
                .semester(semDto)
                .formVersion(fvName)
                .myForm(myFormDto)
                .notifications(notifDtos)
                .build();
    }
}
