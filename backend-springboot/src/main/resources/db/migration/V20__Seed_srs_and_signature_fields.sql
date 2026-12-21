-- Seed SRS default signature fields and core student/summary fields into field_master
INSERT INTO field_master (field_code, field_name, data_type, category, is_required, description, is_active, version)
VALUES
    ('sign_student', 'Chữ ký Sinh viên', 'SIGNATURE', 'SIGNATURE', TRUE, 'Vùng chữ ký điện tử của Sinh viên (mặc định hệ thống)', TRUE, '1.0'),
    ('sign_class', 'Chữ ký Cán bộ lớp', 'SIGNATURE', 'SIGNATURE', TRUE, 'Vùng chữ ký điện tử của Cán bộ lớp (mặc định hệ thống)', TRUE, '1.0'),
    ('sign_dean', 'Chữ ký Trưởng khoa', 'SIGNATURE', 'SIGNATURE', TRUE, 'Vùng chữ ký điện tử của Trưởng khoa (mặc định hệ thống)', TRUE, '1.0'),
    ('student_code', 'Mã số sinh viên', 'STRING', 'HEADER', TRUE, 'Mã số sinh viên theo hồ sơ đào tạo', TRUE, '1.0'),
    ('student_name', 'Họ và tên sinh viên', 'STRING', 'HEADER', TRUE, 'Họ và tên đầy đủ của sinh viên', TRUE, '1.0'),
    ('student_dob', 'Ngày sinh', 'DATE', 'HEADER', FALSE, 'Ngày tháng năm sinh của sinh viên', TRUE, '1.0'),
    ('class_code', 'Lớp sinh hoạt', 'STRING', 'HEADER', TRUE, 'Mã lớp hành chính của sinh viên', TRUE, '1.0'),
    ('faculty_name', 'Khoa / Đơn vị', 'STRING', 'HEADER', TRUE, 'Tên Khoa quản lý sinh viên', TRUE, '1.0'),
    ('semester_name', 'Học kỳ đánh giá', 'STRING', 'HEADER', TRUE, 'Học kỳ áp dụng phiếu ĐRL', TRUE, '1.0'),
    ('academic_year', 'Năm học', 'STRING', 'HEADER', TRUE, 'Năm học áp dụng phiếu ĐRL', TRUE, '1.0'),
    ('student_total', 'Tổng điểm SV tự chấm', 'NUMBER', 'FOOTER', TRUE, 'Tổng điểm rèn luyện sinh viên tự đánh giá (0-100)', TRUE, '1.0'),
    ('class_total', 'Tổng điểm lớp thẩm định', 'NUMBER', 'FOOTER', FALSE, 'Tổng điểm rèn luyện sau khi Cán bộ lớp thẩm định (0-100)', TRUE, '1.0'),
    ('final_total', 'Tổng điểm chốt cuối cùng', 'NUMBER', 'FOOTER', FALSE, 'Tổng điểm rèn luyện chính thức sau khi Trưởng khoa phê duyệt (0-100)', TRUE, '1.0'),
    ('ranking', 'Xếp loại rèn luyện', 'STRING', 'FOOTER', FALSE, 'Xếp loại rèn luyện (Xuất sắc, Tốt, Khá, Trung bình, Yếu, Kém)', TRUE, '1.0')
ON CONFLICT (field_code) DO NOTHING;
