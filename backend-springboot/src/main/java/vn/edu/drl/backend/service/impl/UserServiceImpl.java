package vn.edu.drl.backend.service.impl;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.edu.drl.backend.dao.ClassRepository;
import vn.edu.drl.backend.dao.DepartmentRepository;
import vn.edu.drl.backend.dao.MajorRepository;
import vn.edu.drl.backend.dao.UserRepository;
import vn.edu.drl.backend.dto.request.UserRequest;
import vn.edu.drl.backend.dto.response.UserResponse;
import vn.edu.drl.backend.enu.Role;
import vn.edu.drl.backend.hibernateDao.UserHibernateDao;
import vn.edu.drl.backend.model.ClassEntity;
import vn.edu.drl.backend.model.Department;
import vn.edu.drl.backend.model.Major;
import vn.edu.drl.backend.model.User;
import vn.edu.drl.backend.service.interfaces.UserService;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {
    private final UserRepository repository;
    private final UserHibernateDao hibernateDao;
    private final DepartmentRepository deptRepo;
    private final MajorRepository majorRepo;
    private final ClassRepository classRepo;
    private final PasswordEncoder passwordEncoder;
    private final vn.edu.drl.backend.dao.SignatureLogRepository signatureLogRepository;
    private final vn.edu.drl.backend.service.interfaces.EmailService emailService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.camunda.bpm.engine.RuntimeService camundaRuntimeService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private vn.edu.drl.backend.service.interfaces.StorageService storageService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private vn.edu.drl.backend.dao.SignatureHistoryRepository signatureHistoryRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private vn.edu.drl.backend.dao.ScoreFormRepository scoreFormRepository;

    @Value("${app.security.default-password:}")
    private String configuredDefaultPassword;
    
    public UserServiceImpl(UserRepository repository, 
                           UserHibernateDao hibernateDao, 
                           DepartmentRepository deptRepo, 
                           MajorRepository majorRepo,
                           ClassRepository classRepo, 
                           PasswordEncoder passwordEncoder,
                           vn.edu.drl.backend.dao.SignatureLogRepository signatureLogRepository,
                           vn.edu.drl.backend.service.interfaces.EmailService emailService) { 
        this.repository = repository; 
        this.hibernateDao = hibernateDao;
        this.deptRepo = deptRepo;
        this.majorRepo = majorRepo;
        this.classRepo = classRepo;
        this.passwordEncoder = passwordEncoder;
        this.signatureLogRepository = signatureLogRepository;
        this.emailService = emailService;
    }
    
    public List<User> findAll() { 
        return repository.findAll(org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "id")); 
    }
    
    public List<UserResponse> findUsers(Long deptId, Long classId, String cohort, String role) {
        List<User> users = hibernateDao.filterUsers(deptId, classId, cohort, role);
        return users.stream().map(UserResponse::new).toList();
    }
    
    @Transactional
    public UserResponse create(UserRequest req) {
        if (req.getUserCode() != null && !req.getUserCode().trim().isEmpty() && repository.findByUserCode(req.getUserCode().trim()).isPresent()) {
            throw new vn.edu.drl.backend.exception.BusinessException("Mã người dùng '" + req.getUserCode().trim() + "' đã tồn tại trong hệ thống. Vui lòng nhập mã khác.");
        }
        if (req.getEmail() != null && !req.getEmail().trim().isEmpty() && repository.findByEmail(req.getEmail().trim()).isPresent()) {
            throw new vn.edu.drl.backend.exception.BusinessException("Email '" + req.getEmail().trim() + "' đã tồn tại trong hệ thống. Vui lòng nhập email khác.");
        }
        User u = new User();
        u.setEmail(req.getEmail() != null ? req.getEmail().trim() : null);
        u.setFullName(req.getFullName() != null ? req.getFullName().trim() : null);
        u.setUserCode(req.getUserCode() != null ? req.getUserCode().trim() : null);
        try {
            u.setRole(Role.valueOf(req.getRole()));
        } catch (Exception e) {
            u.setRole(Role.STUDENT);
        }
        if ((u.getRole() == Role.STUDENT || u.getRole() == Role.CLASS_LEADER) && req.getClassId() == null) {
            throw new vn.edu.drl.backend.exception.BusinessException("Trường Lớp là bắt buộc.");
        }
        String initialPwd = resolveInitialPassword();
        u.setPasswordHash(passwordEncoder.encode(initialPwd));
        u.setIsFirstLogin(true);
        u.setMustChangePassword(true);
        u.setPositionTitle(req.getPositionTitle());
        u.setAcademicCohort(req.getAcademicCohort());
        u.setDob(req.getDob());
        if (req.getMajorId() != null) {
            majorRepo.findById(req.getMajorId()).ifPresent(m -> {
                u.setMajor(m);
                if (m.getDepartment() != null) {
                    u.setDepartment(m.getDepartment());
                }
            });
        } else if (req.getEffectiveDeptId() != null) {
            deptRepo.findById(req.getEffectiveDeptId()).ifPresent(u::setDepartment);
        }
        if (req.getClassId() != null) {
            classRepo.findById(req.getClassId()).ifPresent(c -> {
                u.setClassEntity(c);
                if (u.getMajor() == null && c.getMajor() != null) {
                    u.setMajor(c.getMajor());
                }
                if (u.getDepartment() == null && c.getDepartment() != null) {
                    u.setDepartment(c.getDepartment());
                }
                if ((u.getAcademicCohort() == null || u.getAcademicCohort().trim().isEmpty()) && c.getAcademicCohort() != null) {
                    u.setAcademicCohort(c.getAcademicCohort());
                }
            });
        }
        int st = req.getStatus() != null ? req.getStatus() : 1;
        u.setStatus(st);
        u.setIsActive(st == 1);
        User saved = repository.save(u);
        try {
            emailService.sendAccountCreatedEmail(saved, initialPwd);
        } catch (Exception ex) {
            // Non-blocking email
        }
        return new UserResponse(saved);
    }

    @Transactional
    public UserResponse update(Long id, UserRequest req) {
        User u = repository.findById(id).orElseThrow(() -> new vn.edu.drl.backend.exception.BusinessException("Không tìm thấy người dùng"));
        if (req.getUserCode() != null && !req.getUserCode().trim().isEmpty()) {
            repository.findByUserCode(req.getUserCode().trim()).ifPresent(existing -> {
                if (!existing.getId().equals(id)) {
                    throw new vn.edu.drl.backend.exception.BusinessException("Mã người dùng '" + req.getUserCode().trim() + "' đã tồn tại trong hệ thống.");
                }
            });
            u.setUserCode(req.getUserCode().trim());
        }
        if (req.getEmail() != null && !req.getEmail().trim().isEmpty()) {
            repository.findByEmail(req.getEmail().trim()).ifPresent(existing -> {
                if (!existing.getId().equals(id)) {
                    throw new vn.edu.drl.backend.exception.BusinessException("Email '" + req.getEmail().trim() + "' đã tồn tại trong hệ thống.");
                }
            });
        }
        u.setFullName(req.getFullName() != null ? req.getFullName().trim() : u.getFullName());
        u.setEmail(req.getEmail() != null ? req.getEmail().trim() : u.getEmail());
        if (req.getRole() != null) {
            try {
                u.setRole(Role.valueOf(req.getRole()));
            } catch (Exception ignored) {}
        }
        if ((u.getRole() == Role.STUDENT || u.getRole() == Role.CLASS_LEADER) && req.getClassId() == null && u.getClassEntity() == null) {
            throw new vn.edu.drl.backend.exception.BusinessException("Trường Lớp là bắt buộc.");
        }
        u.setPositionTitle(req.getPositionTitle());
        u.setAcademicCohort(req.getAcademicCohort());
        if (req.getDob() != null) {
            u.setDob(req.getDob());
        }
        if (req.getMajorId() != null) {
            majorRepo.findById(req.getMajorId()).ifPresent(m -> {
                u.setMajor(m);
                if (m.getDepartment() != null) {
                    u.setDepartment(m.getDepartment());
                }
            });
        } else if (req.getEffectiveDeptId() != null) {
            u.setMajor(null);
            deptRepo.findById(req.getEffectiveDeptId()).ifPresent(u::setDepartment);
        } else {
            u.setMajor(null);
            u.setDepartment(null);
        }
        if (req.getClassId() != null) {
            classRepo.findById(req.getClassId()).ifPresent(c -> {
                u.setClassEntity(c);
                if (u.getMajor() == null && c.getMajor() != null) {
                    u.setMajor(c.getMajor());
                }
                if (u.getDepartment() == null && c.getDepartment() != null) {
                    u.setDepartment(c.getDepartment());
                }
                if ((u.getAcademicCohort() == null || u.getAcademicCohort().trim().isEmpty()) && c.getAcademicCohort() != null) {
                    u.setAcademicCohort(c.getAcademicCohort());
                }
            });
        } else {
            u.setClassEntity(null);
        }
        if (req.getStatus() != null) {
            u.setStatus(req.getStatus());
            u.setIsActive(req.getStatus() == 1);
        }
        User saved = repository.save(u);
        return new UserResponse(saved);
    }

    @Transactional
    public UserResponse toggleStatus(Long id) {
        User u = repository.findById(id).orElseThrow(() -> new RuntimeException("Not found"));
        int newStatus = (u.getStatus() != null && u.getStatus() == 1) ? 0 : 1;
        if (newStatus == 0) {
            if (u.getRole() == Role.CLASS_LEADER) {
                throw new vn.edu.drl.backend.exception.BusinessException("ERR-034: Không thể vô hiệu hóa: người dùng đang giữ chức Lớp trưởng/Lớp phó.");
            }
            if (scoreFormRepository != null) {
                boolean hasActiveForm = scoreFormRepository.findByStudentIdOrderByCreatedAtDesc(id).stream()
                        .anyMatch(f -> f.getStatus() != null && f.getStatus() != vn.edu.drl.backend.enu.ScoreFormStatus.DEAN_APPROVED
                                && f.getStatus() != vn.edu.drl.backend.enu.ScoreFormStatus.EXPIRED);
                if (hasActiveForm) {
                    throw new vn.edu.drl.backend.exception.BusinessException("ERR-034: Không thể vô hiệu hóa: người dùng còn phiếu đang xử lý.");
                }
            }
        }
        u.setStatus(newStatus);
        u.setIsActive(newStatus == 1);
        User saved = repository.save(u);
        return new UserResponse(saved);
    }
    
    public byte[] generateExcelTemplate() {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Users");
            Row header = sheet.createRow(0);
            String[] columns = {"Mã người dùng *", "Họ và tên *", "Ngày sinh (YYYY-MM-DD)", "Email *", "Vai trò *", "Mã ngành", "Mã khoa", "Mã phòng ban", "Mã lớp", "Niên khóa (ví dụ: 2023-2027)", "Trạng thái (1/0)"};
            for (int i = 0; i < columns.length; i++) {
                header.createCell(i).setCellValue(columns[i]);
            }

            Row sample = sheet.createRow(1);
            sample.createCell(0).setCellValue("SV2026001");
            sample.createCell(1).setCellValue("Nguyễn Văn An");
            sample.createCell(2).setCellValue("2005-10-15");
            sample.createCell(3).setCellValue("nguyenvana@vju.ac.vn");
            sample.createCell(4).setCellValue("STUDENT");
            sample.createCell(5).setCellValue("BCSE");
            sample.createCell(6).setCellValue("CNTT");
            sample.createCell(7).setCellValue("");
            sample.createCell(8).setCellValue("IT01");
            sample.createCell(9).setCellValue("2023-2027");
            sample.createCell(10).setCellValue("1");

            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Error generating template", e);
        }
    }
    
    @Transactional
    public Map<String, Object> importFromExcel(MultipartFile file, boolean preview) {
        Map<String, Object> result = new HashMap<>();
        List<String> errors = new ArrayList<>();
        int validRows = 0;
        int invalidRows = 0;
        
        List<User> usersToSave = new ArrayList<>();
        Map<String, String> tempPasswordsByEmail = new HashMap<>();
        DataFormatter formatter = new DataFormatter();
        Set<String> seenEmails = new HashSet<>();
        Set<String> seenUserCodes = new HashSet<>();

        try (InputStream is = file.getInputStream(); Workbook workbook = WorkbookFactory.create(is)) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet.getPhysicalNumberOfRows() <= 1) {
                result.put("validRows", 0);
                result.put("invalidRows", 0);
                result.put("errors", List.of("File Excel không có dữ liệu để nhập."));
                return result;
            }

            // Map header column indices dynamically
            Row headerRow = sheet.getRow(0);
            Map<String, Integer> colMap = new HashMap<>();
            if (headerRow != null) {
                for (int c = 0; c < headerRow.getLastCellNum(); c++) {
                    String h = getCellString(formatter, headerRow.getCell(c)).toLowerCase().trim();
                    if (h.contains("mã người dùng") || h.contains("mã sv") || (h.startsWith("mã") && !h.contains("khoa") && !h.contains("ngành") && !h.contains("lớp") && !h.contains("phòng"))) {
                        colMap.put("userCode", c);
                    } else if (h.contains("họ") || h.contains("họ và tên")) {
                        colMap.put("fullName", c);
                    } else if (h.contains("ngày sinh") || h.contains("sinh") || h.contains("dob")) {
                        colMap.put("dob", c);
                    } else if (h.contains("email")) {
                        colMap.put("email", c);
                    } else if (h.contains("vai trò") || h.contains("role")) {
                        colMap.put("role", c);
                    } else if (h.contains("ngành") || h.contains("major")) {
                        colMap.put("major", c);
                    } else if (h.contains("khoa") || h.contains("dept")) {
                        colMap.put("dept", c);
                    } else if (h.contains("phòng") || h.contains("office")) {
                        colMap.put("office", c);
                    } else if (h.contains("lớp") || h.contains("class")) {
                        colMap.put("class", c);
                    } else if (h.contains("khóa") || h.contains("cohort")) {
                        colMap.put("cohort", c);
                    } else if (h.contains("trạng thái") || h.contains("status")) {
                        colMap.put("status", c);
                    }
                }
            }

            boolean hasHeaderMap = colMap.containsKey("email") || colMap.containsKey("fullName");
            
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (isRowEmpty(row, formatter)) continue;
                
                try {
                    String userCode, fullName, email, roleStr, deptCode, officeCode, classCode, cohort, statusStr, majorCode;
                    LocalDate dob = null;

                    if (hasHeaderMap) {
                        userCode = colMap.containsKey("userCode") ? getCellString(formatter, row.getCell(colMap.get("userCode"))) : "";
                        fullName = colMap.containsKey("fullName") ? getCellString(formatter, row.getCell(colMap.get("fullName"))) : "";
                        email = colMap.containsKey("email") ? getCellString(formatter, row.getCell(colMap.get("email"))) : "";
                        roleStr = colMap.containsKey("role") ? getCellString(formatter, row.getCell(colMap.get("role"))) : "";
                        majorCode = colMap.containsKey("major") ? getCellString(formatter, row.getCell(colMap.get("major"))) : "";
                        deptCode = colMap.containsKey("dept") ? getCellString(formatter, row.getCell(colMap.get("dept"))) : "";
                        officeCode = colMap.containsKey("office") ? getCellString(formatter, row.getCell(colMap.get("office"))) : "";
                        classCode = colMap.containsKey("class") ? getCellString(formatter, row.getCell(colMap.get("class"))) : "";
                        cohort = colMap.containsKey("cohort") ? getCellString(formatter, row.getCell(colMap.get("cohort"))) : "";
                        statusStr = colMap.containsKey("status") ? getCellString(formatter, row.getCell(colMap.get("status"))) : "";

                        if (colMap.containsKey("dob")) {
                            dob = parseDobCell(row.getCell(colMap.get("dob")), formatter);
                        }
                    } else if (row.getLastCellNum() >= 11) {
                        userCode = getCellString(formatter, row.getCell(0));
                        fullName = getCellString(formatter, row.getCell(1));
                        dob = parseDobCell(row.getCell(2), formatter);
                        email = getCellString(formatter, row.getCell(3));
                        roleStr = getCellString(formatter, row.getCell(4));
                        majorCode = getCellString(formatter, row.getCell(5));
                        deptCode = getCellString(formatter, row.getCell(6));
                        officeCode = getCellString(formatter, row.getCell(7));
                        classCode = getCellString(formatter, row.getCell(8));
                        cohort = getCellString(formatter, row.getCell(9));
                        statusStr = getCellString(formatter, row.getCell(10));
                    } else {
                        userCode = getCellString(formatter, row.getCell(0));
                        fullName = getCellString(formatter, row.getCell(1));
                        email = getCellString(formatter, row.getCell(2));
                        roleStr = getCellString(formatter, row.getCell(3));
                        majorCode = "";
                        deptCode = getCellString(formatter, row.getCell(4));
                        officeCode = getCellString(formatter, row.getCell(5));
                        classCode = getCellString(formatter, row.getCell(6));
                        cohort = getCellString(formatter, row.getCell(7));
                        statusStr = getCellString(formatter, row.getCell(8));
                    }
                    
                    if (fullName.isEmpty()) {
                        errors.add("Dòng " + (i + 1) + ": Họ và tên không được để trống");
                        invalidRows++;
                        continue;
                    }
                    if (email.isEmpty()) {
                        errors.add("Dòng " + (i + 1) + ": Email không được để trống");
                        invalidRows++;
                        continue;
                    }

                    if (seenEmails.contains(email.toLowerCase())) {
                        errors.add("Dòng " + (i + 1) + ": Email '" + email + "' bị trùng lặp trong file tải lên");
                        invalidRows++;
                        continue;
                    }
                    if (repository.findByEmail(email).isPresent()) {
                        errors.add("Dòng " + (i + 1) + ": Email '" + email + "' đã tồn tại trong hệ thống");
                        invalidRows++;
                        continue;
                    }
                    seenEmails.add(email.toLowerCase());

                    if (!userCode.isEmpty()) {
                        if (seenUserCodes.contains(userCode.toLowerCase())) {
                            errors.add("Dòng " + (i + 1) + ": Mã người dùng '" + userCode + "' bị trùng lặp trong file tải lên");
                            invalidRows++;
                            continue;
                        }
                        if (repository.findByUserCode(userCode).isPresent()) {
                            errors.add("Dòng " + (i + 1) + ": Mã người dùng '" + userCode + "' đã tồn tại trong hệ thống");
                            invalidRows++;
                            continue;
                        }
                        seenUserCodes.add(userCode.toLowerCase());
                    }
                    
                    User u = new User();
                    u.setUserCode(userCode.isEmpty() ? null : userCode);
                    u.setFullName(fullName);
                    u.setEmail(email);
                    u.setDob(dob);

                    try {
                        u.setRole(Role.valueOf(roleStr.trim().toUpperCase()));
                    } catch (Exception e) {
                        u.setRole(Role.STUDENT);
                    }
                    String initialPwd = resolveInitialPassword();
                    u.setPasswordHash(passwordEncoder.encode(initialPwd));
                    tempPasswordsByEmail.put(email, initialPwd);
                    u.setIsFirstLogin(true);
                    u.setMustChangePassword(true);
                    
                    if (!majorCode.isEmpty()) {
                        var majorOpt = majorRepo.findByMajorCode(majorCode);
                        if (majorOpt.isPresent()) {
                            u.setMajor(majorOpt.get());
                            if (majorOpt.get().getDepartment() != null) {
                                u.setDepartment(majorOpt.get().getDepartment());
                            }
                        }
                    }

                    if (!deptCode.isEmpty() && u.getDepartment() == null) {
                        Department d = deptRepo.findByDeptCode(deptCode).orElse(null);
                        if (d != null) u.setDepartment(d);
                    }
                    
                    if (!classCode.isEmpty()) {
                        ClassEntity c = classRepo.findByClassCode(classCode).orElse(null);
                        if (c != null) {
                            u.setClassEntity(c);
                            if (u.getMajor() == null && c.getMajor() != null) {
                                u.setMajor(c.getMajor());
                            }
                            if (u.getDepartment() == null && c.getDepartment() != null) {
                                u.setDepartment(c.getDepartment());
                            }
                            if (cohort.isEmpty() && c.getAcademicCohort() != null) {
                                cohort = c.getAcademicCohort();
                            }
                        }
                    }

                    if (!officeCode.isEmpty()) {
                        u.setPositionTitle(officeCode);
                    }
                    
                    u.setAcademicCohort(cohort.isEmpty() ? null : cohort);
                    int importStatus = ("0".equals(statusStr) || "Vô hiệu hóa".equalsIgnoreCase(statusStr)) ? 0 : 1;
                    u.setStatus(importStatus);
                    u.setIsActive(importStatus == 1);
                    
                    usersToSave.add(u);
                    validRows++;
                } catch (Exception ex) {
                    errors.add("Dòng " + (i + 1) + ": Lỗi định dạng - " + ex.getMessage());
                    invalidRows++;
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Lỗi đọc file Excel: " + e.getMessage(), e);
        }

        if (!preview && !usersToSave.isEmpty()) {
            List<User> savedList = repository.saveAll(usersToSave);
            for (User u : savedList) {
                try {
                    String tempPwd = tempPasswordsByEmail.getOrDefault(u.getEmail(), resolveInitialPassword());
                    emailService.sendAccountCreatedEmail(u, tempPwd);
                } catch (Exception ex) {
                    // Non-blocking
                }
            }
        }

        result.put("validRows", validRows);
        result.put("invalidRows", invalidRows);
        result.put("errors", errors);
        return result;
    }

    private LocalDate parseDobCell(Cell cell, DataFormatter formatter) {
        if (cell == null) return null;
        try {
            if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate();
            }
            String s = getCellString(formatter, cell).trim();
            if (s.isEmpty()) return null;
            String[] patterns = {"yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "d/M/yyyy", "yyyy/MM/dd"};
            for (String p : patterns) {
                try {
                    return LocalDate.parse(s, java.time.format.DateTimeFormatter.ofPattern(p));
                } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
        return null;
    }
    
    public byte[] exportToExcel(Long deptId, Long classId, String cohort, String role) {
        List<User> users = hibernateDao.filterUsers(deptId, classId, cohort, role);
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Export");
            Row header = sheet.createRow(0);
            String[] columns = {"STT", "Họ và tên", "Mã sinh viên", "Khóa", "Email", "Role"};
            for (int i = 0; i < columns.length; i++) {
                header.createCell(i).setCellValue(columns[i]);
            }
            
            int rowIdx = 1;
            for (User u : users) {
                Row row = sheet.createRow(rowIdx++);
                row.createCell(0).setCellValue((double) rowIdx - 1);
                row.createCell(1).setCellValue(u.getFullName() != null ? u.getFullName() : "");
                row.createCell(2).setCellValue(u.getUserCode() != null ? u.getUserCode() : "");
                row.createCell(3).setCellValue(u.getAcademicCohort() != null ? u.getAcademicCohort() : "");
                row.createCell(4).setCellValue(u.getEmail() != null ? u.getEmail() : "");
                row.createCell(5).setCellValue(u.getRole() != null ? u.getRole().name() : "");
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Export failed", e);
        }
    }
    
    private boolean isRowEmpty(Row row, DataFormatter formatter) {
        if (row == null) return true;
        for (int c = row.getFirstCellNum(); c < row.getLastCellNum(); c++) {
            Cell cell = row.getCell(c);
            if (cell != null && cell.getCellType() != CellType.BLANK) {
                String val = formatter.formatCellValue(cell).trim();
                if (!val.isEmpty()) return false;
            }
        }
        return true;
    }

    private String getCellString(DataFormatter formatter, Cell cell) {
        if (cell == null) return "";
        return formatter.formatCellValue(cell).trim();
    }

    @Override
    @Transactional
    public String updateSignatureSpecimen(Long userId, String signatureUrl) {
        User user = repository.findById(userId)
                .orElseThrow(() -> new RuntimeException("USER_NOT_FOUND"));

        boolean isDummyOrCorrupted = user.getSignatureSpecimenUrl() == null 
                || user.getSignatureSpecimenUrl().trim().isEmpty()
                || user.getSignatureSpecimenUrl().contains("AAAAEAAAAB")
                || user.getSignatureSpecimenUrl().contains("DIGITALLY")
                || user.getSignatureSpecimenUrl().length() < 100;

        // BUS-AUTH03-04: Người dùng được phép chủ động thay đổi/cập nhật lại chữ ký cá nhân (hệ thống lưu lịch sử và gửi email thông báo EML-03)

        boolean keepingExistingSignature = false;
        if (signatureUrl == null || signatureUrl.trim().isEmpty()) {
            // BR-08: Nếu user không up ảnh mới nhưng đã có ảnh cũ hợp lệ, giữ nguyên ảnh cũ
            if (!isDummyOrCorrupted) {
                signatureUrl = user.getSignatureSpecimenUrl();
                keepingExistingSignature = true;
            } else {
                throw new vn.edu.drl.backend.exception.BusinessException("ERR-011: Vui lòng tải lên ảnh chữ ký hợp lệ (PNG hoặc JPG/JPEG).");
            }
        }

        if (!keepingExistingSignature) {
            String rawInputSig = signatureUrl.trim();
            validateSignatureImageFormat(rawInputSig);
            signatureUrl = vn.edu.drl.backend.service.engine.ImageConversionUtils.ensureStandardWebImage(rawInputSig);
            String convertedSig = signatureUrl;
            signatureUrl = vn.edu.drl.backend.service.engine.ImageConversionUtils.removeBackground(signatureUrl);

            // Chặn tải ảnh chữ ký có dung lượng vượt quá 2MB (ERR-012) và ảnh gốc nhỏ hơn 300x100px (ERR-013)
            validateSignatureSizeAndDimensions(rawInputSig, false);
            validateSignatureSizeAndDimensions(convertedSig, false);
            if (signatureUrl != null && signatureUrl.startsWith("data:")) {
                int commaIdx = signatureUrl.indexOf(",");
                String base64Payload = commaIdx >= 0 ? signatureUrl.substring(commaIdx + 1) : signatureUrl;
                long estimatedBytes = (long) (base64Payload.length() * 0.75);
                if (estimatedBytes > 2L * 1024 * 1024) {
                    throw new vn.edu.drl.backend.exception.BusinessException("ERR-012: File vượt quá dung lượng tối đa 2MB.");
                }
            }
        }

        String oldHash = user.getSignatureHash();
        // BR-08: Tạo mã băm SHA-256 kèm salt ngẫu nhiên và thông tin định danh người dùng (không check trùng ảnh giữa các user)
        String salt = java.util.UUID.randomUUID().toString();
        String hashHex = computeSha256Hex(userId + ":" + salt + ":" + signatureUrl);

        // NFR-SEC-04: Mã hóa và lưu bản sao lên MinIO bucket signatures (Private)
        if (!keepingExistingSignature && storageService != null && signatureUrl.startsWith("data:")) {
            try {
                int commaIdx = signatureUrl.indexOf(",");
                String base64Payload = commaIdx >= 0 ? signatureUrl.substring(commaIdx + 1).trim() : signatureUrl.trim();
                byte[] rawBytes = java.util.Base64.getDecoder().decode(base64Payload);
                byte[] encryptedBytes = encryptSignatureBytes(rawBytes, userId);
                storageService.uploadBytes(encryptedBytes, "signatures", "application/octet-stream");
            } catch (Exception ignored) {
                // Non-blocking fallback when MinIO is unavailable in dev/unit test
            }
        }

        // 2. Persist signature (BUS-AUTH03-04: không khóa cứng người dùng sau lần lưu đầu)
        user.setSignatureSpecimenUrl(signatureUrl);
        user.setSignatureHash(hashHex);
        user.setSignatureRegisteredAt(java.time.Instant.now());
        user.setIsSignatureLocked(false);
        user.setSignatureUnlockedUntil(null);
        repository.saveAndFlush(user);

        // Ghi lịch sử thay đổi chữ ký (UC-AUTH-03)
        if (signatureHistoryRepository != null) {
            try {
                vn.edu.drl.backend.model.SignatureHistory hist = new vn.edu.drl.backend.model.SignatureHistory();
                hist.setUserId(userId);
                hist.setOldHash(oldHash);
                hist.setNewHash(hashHex);
                hist.setChangedById(userId);
                hist.setChangedByName(user.getFullName());
                signatureHistoryRepository.save(hist);
            } catch (Exception ignored) {}
        }

        // EML-03: Gửi email thông báo thay đổi chữ ký số
        if (oldHash != null && !oldHash.isEmpty()) {
            try {
                emailService.sendSignatureChangedEmail(user, hashHex.substring(0, Math.min(12, hashHex.length())) + "...");
            } catch (Exception ignored) {}
        }

        // Hoàn tất quy trình Camunda (nếu user đang có timer chờ 7 ngày)
        if (camundaRuntimeService != null) {
            try {
                camundaRuntimeService.createMessageCorrelation("MSG_SIGNATURE_CHANGED")
                        .processInstanceBusinessKey("sig-perm-" + userId)
                        .correlateAll();
            } catch (Exception ignored) {}
        }

        // 3. Backfill any existing signature logs for this signer that were placeholder or dummy
        try {
            List<vn.edu.drl.backend.model.SignatureLog> logs = signatureLogRepository.findBySignerId(userId);
            for (vn.edu.drl.backend.model.SignatureLog log : logs) {
                if (log.getSignatureImgUrl() == null || log.getSignatureImgUrl().contains("DIGITALLY") || log.getSignatureImgUrl().length() < 100) {
                    log.setSignatureImgUrl(signatureUrl);
                    log.setSha256Hash(hashHex);
                    signatureLogRepository.save(log);
                }
            }
        } catch (Exception ignored) {}

        return hashHex;
    }

    @Override
    @Transactional
    public Map<String, Object> updateSignature(Long userId, String signatureUrl) {
        String hashHex = updateSignatureSpecimen(userId, signatureUrl);
        User user = repository.findById(userId).orElseThrow(() -> new RuntimeException("USER_NOT_FOUND"));
        Map<String, Object> res = new HashMap<>();
        res.put("signature", user.getSignatureSpecimenUrl());
        res.put("signatureHash", hashHex);
        res.put("isSignatureLocked", Boolean.TRUE.equals(user.getIsSignatureLocked()));
        res.put("signatureRegisteredAt", user.getSignatureRegisteredAt());
        return res;
    }

    @Override
    public List<vn.edu.drl.backend.model.SignatureHistory> getSignatureHistory(Long userId) {
        if (signatureHistoryRepository == null || userId == null) {
            return List.of();
        }
        return signatureHistoryRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    private void validateSignatureImageFormat(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-011: Định dạng ảnh chữ ký không hợp lệ. Chỉ chấp nhận ảnh PNG hoặc JPG/JPEG.");
        }
        String lower = dataUrl.toLowerCase();
        boolean validPrefix = lower.startsWith("data:image/png;base64,")
                || lower.startsWith("data:image/jpeg;base64,")
                || lower.startsWith("data:image/jpg;base64,");
        if (!validPrefix) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-011: Định dạng ảnh chữ ký không hợp lệ. Chỉ chấp nhận ảnh PNG hoặc JPG/JPEG.");
        }
        int commaIdx = dataUrl.indexOf(',');
        if (commaIdx < 0) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-011: Dữ liệu ảnh chữ ký không hợp lệ.");
        }
        String base64Payload = dataUrl.substring(commaIdx + 1).replaceAll("\\s+", "");
        if (base64Payload.isEmpty()) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-011: Dữ liệu ảnh chữ ký trống.");
        }
        byte[] bytes;
        try {
            bytes = java.util.Base64.getDecoder().decode(base64Payload);
        } catch (IllegalArgumentException e) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-011: Dữ liệu ảnh chữ ký không phải Base64 hợp lệ.");
        }
        if (bytes.length > 2L * 1024 * 1024) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-012: File vượt quá dung lượng tối đa 2MB.");
        }
        boolean isPng = bytes.length >= 4
                && (bytes[0] & 0xFF) == 0x89
                && (bytes[1] & 0xFF) == 0x50
                && (bytes[2] & 0xFF) == 0x4E
                && (bytes[3] & 0xFF) == 0x47;
        boolean isJpeg = bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF;
        if (!isPng && !isJpeg) {
            throw new vn.edu.drl.backend.exception.BusinessException("ERR-011: Nội dung tệp không phải ảnh PNG hoặc JPG/JPEG hợp lệ.");
        }
    }

    private byte[] encryptSignatureBytes(byte[] plainBytes, Long userId) throws Exception {
        byte[] keyBytes = java.security.MessageDigest.getInstance("SHA-256")
                .digest(("eform-vju-sig-aes-key-" + userId).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        javax.crypto.spec.SecretKeySpec keySpec = new javax.crypto.spec.SecretKeySpec(keyBytes, "AES");
        javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding");
        byte[] iv = new byte[12];
        new java.security.SecureRandom().nextBytes(iv);
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, keySpec, new javax.crypto.spec.GCMParameterSpec(128, iv));
        byte[] cipherText = cipher.doFinal(plainBytes);
        byte[] out = new byte[iv.length + cipherText.length];
        System.arraycopy(iv, 0, out, 0, iv.length);
        System.arraycopy(cipherText, 0, out, iv.length, cipherText.length);
        return out;
    }

    @Override
    public void validateSignatureNotDuplicate(Long userId, String signatureUrl) {
        // BR-Signature: Không kiểm tra trùng lặp ảnh chữ ký giữa các tài khoản khác nhau.
        if (signatureUrl == null || signatureUrl.trim().isEmpty()) {
            throw new RuntimeException("Vui lòng tải lên ảnh chữ ký hợp lệ.");
        }
    }

    private void validateSignatureSizeAndDimensions(String signatureUrl, boolean forceDimensionCheck) {
        if (signatureUrl == null) return;
        if (signatureUrl.startsWith("data:")) {
            int commaIdx = signatureUrl.indexOf(",");
            String base64Payload = commaIdx >= 0 ? signatureUrl.substring(commaIdx + 1) : signatureUrl;
            long estimatedBytes = (long) (base64Payload.length() * 0.75);
            if (estimatedBytes > 2L * 1024 * 1024) {
                throw new RuntimeException("ERR-012: File vượt quá dung lượng tối đa 2MB.");
            }
        }
        if (signatureUrl.startsWith("data:image/") && !signatureUrl.startsWith("data:image/svg+xml")) {
            try {
                int commaIdx = signatureUrl.indexOf(",");
                String base64Payload = commaIdx >= 0 ? signatureUrl.substring(commaIdx + 1).trim() : signatureUrl.trim();
                byte[] imgBytes = java.util.Base64.getDecoder().decode(base64Payload);
                java.awt.image.BufferedImage bufferedImage = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(imgBytes));
                if (bufferedImage != null) {
                    int w = bufferedImage.getWidth();
                    int h = bufferedImage.getHeight();
                    int transparentCount = 0;
                    for (int y = 0; y < Math.min(10, h); y++) {
                        for (int x = 0; x < Math.min(10, w); x++) {
                            if (((bufferedImage.getRGB(x, y) >> 24) & 0xFF) < 50) {
                                transparentCount++;
                            }
                        }
                    }
                    boolean alreadyAutoTrimmed = transparentCount > 5;
                    if ((forceDimensionCheck || !alreadyAutoTrimmed) && (w < 300 || h < 100)) {
                        throw new IllegalArgumentException("ERR-013: Ảnh nhỏ hơn kích thước tối thiểu (300×100px).");
                    }
                }
            } catch (IllegalArgumentException ex) {
                throw new RuntimeException(ex.getMessage());
            } catch (Exception ignored) {}
        }
    }

    @Override
    @Transactional
    public UserResponse grantSignatureChange(Long id) {
        User u = repository.findById(id).orElseThrow(() -> new vn.edu.drl.backend.exception.BusinessException("Không tìm thấy người dùng"));
        u.setIsSignatureLocked(false);
        java.time.Instant expiry = java.time.Instant.now().plus(7, java.time.temporal.ChronoUnit.DAYS);
        u.setSignatureUnlockedUntil(expiry);
        User saved = repository.save(u);

        String businessKey = "sig-perm-" + id;
        if (camundaRuntimeService != null) {
            try {
                // Hủy các instance cũ nếu còn tồn tại để tránh trùng timer 7 ngày
                var existing = camundaRuntimeService.createProcessInstanceQuery()
                        .processDefinitionKey("signature-change-permission")
                        .processInstanceBusinessKey(businessKey)
                        .active()
                        .list();
                for (var pi : existing) {
                    camundaRuntimeService.deleteProcessInstance(pi.getId(), "Superseded by new admin grant");
                }
                Map<String, Object> vars = new HashMap<>();
                vars.put("userId", id);
                vars.put("expiryMillis", expiry.toEpochMilli());
                camundaRuntimeService.startProcessInstanceByKey("signature-change-permission", businessKey, vars);
                return new UserResponse(saved);
            } catch (Exception ex) {
                // Fallback gửi email trực tiếp nếu Camunda chưa sẵn sàng
            }
        }

        try {
            emailService.sendSignaturePermissionEmail(saved, expiry);
        } catch (Exception ex) {
            // Non-blocking
        }
        return new UserResponse(saved);
    }

    private String computeSha256Hex(String input) {
        if (input == null) return "";
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return java.util.UUID.randomUUID().toString().replace("-", "");
        }
    }

    private String resolveInitialPassword() {
        return (configuredDefaultPassword != null && !configuredDefaultPassword.isBlank())
                ? configuredDefaultPassword
                : java.util.UUID.randomUUID().toString();
    }
}
