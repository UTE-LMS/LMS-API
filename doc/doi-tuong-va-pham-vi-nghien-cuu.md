# Đối tượng và Phạm vi Nghiên cứu Hệ thống LMS-API

## 1. Đối tượng nghiên cứu

### Đối tượng cốt lõi

Quy trình tiếp nhận điểm đánh giá sau khi thi (theo từng câu hỏi/tiêu chí gắn chuẩn đầu ra học phần), đo lường, phân tích đa chiều và truy vết mức độ đạt chuẩn đầu ra giáo dục dựa trên kết quả đầu ra (_Outcome-Based Education - OBE_) trong đào tạo đại học, cùng hệ thống thông tin hỗ trợ tự động hóa quy trình này.

### Thực thể dữ liệu và quan hệ cấu trúc

Trọng tâm nghiên cứu là chuỗi quan hệ dữ liệu có phiên bản và tính kế thừa phân tầng xuyên suốt các cấp độ chuẩn đầu ra trong đào tạo đại học, bao gồm:

- Cơ cấu quản lý theo **Khoa**, cấu trúc chương trình đào tạo, phiên bản CTĐT, chuẩn đầu ra cấp chương trình, chỉ số thực hiện kèm trọng số và khung phân bổ học phần (kèm học phần tiên quyết và học phần học trước).
- Danh mục học phần thuộc Khoa, đề cương chi tiết theo phiên bản, **chương học của đề cương**, chuẩn đầu ra học phần và **ma trận liên kết trọng số giữa CLO và PI tách độc lập theo từng phiên bản CTĐT**.
- **Năm học - Học kỳ (mỗi năm học gồm 3 học kỳ `HK1`, `HK2`, `HK3`)**, danh mục **sinh viên theo Khoa**, lớp học phần, danh sách ghi danh, hoạt động đánh giá (gồm khung mẫu đề cương và bài đánh giá lớp, gắn chương học, ma trận câu hỏi/tiêu chí - CLO, mức Bloom và tỷ lệ đóng góp).
- Dữ liệu lô nhập điểm, điểm số chi tiết gắn liền với từng CLO trên từng câu hỏi/tiêu chí, kết quả đo lường sinh viên và kết quả tổng hợp xuyên suốt **4 cấp độ chuẩn đầu ra**: (CLO theo từng bài đánh giá) -> (CLO tích lũy toàn học phần) -> (Chỉ số thực hiện) -> (Chuẩn đầu ra chương trình), cùng các lượt tính toán, báo cáo snapshot và nhật ký kiểm toán.

### Nhóm tác nhân người dùng (4 vai trò cốt lõi)

Hệ thống phân quyền theo 4 vai trò cốt lõi:

- **Quản trị viên hệ thống (`ADMIN`):** Toàn quyền quản trị trên mọi phạm vi; quản lý tài khoản người dùng (trừ sinh viên), danh mục Khoa, phân công/điều chuyển nhân sự quản lý Khoa, quản lý năm học – học kỳ, đồng thời có toàn quyền vận hành các tiến trình học thuật, nhập điểm, đo lường, báo cáo và tra cứu nhật ký kiểm toán toàn hệ thống.
- **Trưởng khoa (`DEAN`):** Quản lý toàn diện trong phạm vi Khoa được phân công, bao gồm quản lý CTĐT, phiên bản CTĐT (PLO, PI, khung học phần), danh mục học phần thuộc Khoa, phân công giảng viên biên soạn đề cương, quản lý đề cương/chương học, thiết lập liên kết CLO–PI (kể cả học phần liên khoa cho CTĐT của Khoa mình), quản lý sinh viên thuộc Khoa, mở và quản lý lớp học phần/ghi danh, kích hoạt tính toán 4 cấp độ, khai thác báo cáo/phân tích đa chiều và tra cứu nhật ký kiểm toán trong phạm vi Khoa (không trực tiếp khóa/mở khóa ma trận đề hay nhập/xác nhận lô điểm lớp).
- **Phó trưởng khoa (`VICE_DEAN`):** Có cùng ma trận quyền và phạm vi quản trị theo Khoa như Trưởng khoa theo quy định phân quyền hiện hành, phối hợp điều hành CTĐT, học phần, đề cương, sinh viên, lớp học phần, đo lường và báo cáo trong Khoa phụ trách.
- **Giảng viên (`LECTURER`):** Biên soạn/import đề cương, chương học và khung bài đánh giá mẫu cho học phần được Khoa chỉ định; với các lớp học phần được phân công giảng dạy, thực hiện xem/import ghi danh sinh viên, thiết lập/import bài đánh giá lớp và ma trận câu hỏi–CLO, tự khóa/mở khóa ma trận đề, tải mẫu và nhập điểm theo lô, xem/xuất bảng điểm, kích hoạt tính toán phạm vi lớp, truy vết kết quả lớp và khai thác báo cáo cùng phân tích đa chiều trong phạm vi lớp phụ trách.

---

## 2. Phạm vi nghiên cứu

### Về phạm vi nghiệp vụ

Đề tài tập trung xây dựng và hoàn thiện 6 phân hệ chức năng chuyên biệt:

1. **Quản lý người dùng, xác thực bảo mật và phân quyền phạm vi:** Đăng nhập mật khẩu (BCrypt, chính sách 8-72 byte UTF-8, chống timing attack) và đăng nhập Google, cưỡng chế đổi mật khẩu lần đầu tại server, thu hồi phiên tức thì; kiểm soát quyền truy cập đa vai trò theo phép hợp và nguyên lý Fail-Closed theo Khoa, học phần soạn đề cương và lớp giảng dạy.
2. **Quản lý Khoa, chương trình đào tạo và chuẩn đầu ra (PLO/PI):** Tra cứu công khai danh mục học thuật; quản lý Khoa, ngành/CTĐT, vòng đời phiên bản CTĐT, tập PLO (phân loại, mức năng lực, ngưỡng đạt), PI (trọng số tổng `1.0` trong mỗi PLO, ngưỡng đạt) và khung học phần CTĐT (học kỳ, tín chỉ, loại môn, nhóm kiến thức, tiên quyết/học trước) qua import hàng loạt CSV/Excel (`.xlsx` hỗ trợ mẫu 2 sheet `PLO`/`PI`); bảo vệ bất biến dữ liệu.
3. **Quản lý học phần, đề cương chi tiết, chương học và liên kết CLO-PI liên khoa:** Quản lý danh mục học phần theo Khoa và chỉ định giảng viên soạn đề cương; quản lý vòng đời đề cương, import đồng thời CLO (mức Bloom, ngưỡng đạt) và chương học gắn CLO (Excel 2 sheet hoặc CSV 2 tệp); tách độc lập luồng import ánh xạ CLO-PI cho học phần dùng chung liên khoa (tự động bảo toàn và remap liên kết khi re-import đề cương).
4. **Quản lý học kỳ, sinh viên, lớp học phần, bài đánh giá và nhập điểm theo lô:** Tạo năm học tự sinh 3 học kỳ (`HK1`, `HK2`, `HK3`); quản lý/import sinh viên theo Khoa và trạng thái học vụ; mở lớp học phần và quản lý ghi danh; thiết lập/import khung đánh giá đề cương và bài đánh giá lớp, gắn chương học, kiểm tra độ phủ CLO/Bloom, độ phủ CLO theo chương và độ bám sát chuẩn đầu ra toàn lớp; tự khóa/mở khóa ma trận đề và nhập điểm thô theo từng CLO của từng câu hỏi qua tệp CSV/Excel/Moodle export theo quy trình 3 bước (`Upload -> Validate -> Confirm`, kèm `Preview` và `Rollback`) có lưu snapshot tệp gốc (checksum), báo lỗi từng dòng/cột, ghi điểm an toàn bằng MongoDB Transaction và xem/xuất bảng điểm CSV/XLSX.
5. **Động cơ đo lường chuẩn đầu ra 4 cấp độ:** Tự động hóa tính toán từ điểm câu hỏi-CLO xuyên suốt 4 cấp độ (`Bài kiểm tra -> CLO -> PI -> PLO`) theo phạm vi; xử lý học lại theo lần học gần nhất, phân biệt thiếu dữ liệu với điểm `0.0`; tổng hợp thống kê; chống chạy trùng và đánh dấu lỗi thời khi điểm thay đổi.
6. **Báo cáo chuẩn đầu ra, phân tích đa chiều đa chiều, truy vết ngược và kiểm toán:** Sinh báo cáo snapshot kèm ghi chú giới hạn dữ liệu và xuất CSV/Excel; phân tích ma trận cross-tab kèm xuất CSV hoặc Excel `.xlsx` sheet có nhúng biểu đồ thanh ngang nhóm chuẩn Excel; truy vết ngược đa tầng từ kết quả `PLO`/`PI`/`CLO`/`Bài kiểm tra` về bản ghi điểm, lô nhập và đúng dòng trong tệp gốc; nhật ký kiểm toán phân tách theo Khoa.

### Về phạm vi công nghệ

- **Kiến trúc tổng thể:** Ứng dụng Web Client - Server tách biệt hai kho mã nguồn, Backend theo mô hình nguyên khối phân tầng (`Controller -> Service -> Repository`), giao tiếp thông qua RESTful API (JSON và multipart CSV/XLSX).
- **Frontend:** Phát triển trên nền tảng **Angular 21**, sử dụng **TypeScript** và **TailwindCSS**.
- **Backend:** Xây dựng bằng ngôn ngữ **Java 25**, nền tảng **Spring Boot 4.1.2**, tích hợp **Spring Security** với **Spring OAuth2 Resource Server**.
- **Cơ sở dữ liệu:** Hệ quản trị cơ sở dữ liệu NoSQL **MongoDB 8.0**.
- **Chất lượng mã nguồn và CI/CD:** Pipeline **GitHub Actions 6 chặng**, kiểm thử tích hợp JUnit/Spring Boot Test trên MongoDB Replica Set thật, đo độ phủ **JaCoCo** (>= 70% các gói lõi), kiểm tra tĩnh **Spotless**, **SpotBugs**, **PMD-CPD**, quét bí mật/phụ thuộc **Gitleaks**, **Trivy** và đóng gói **Docker/GHCR**.
