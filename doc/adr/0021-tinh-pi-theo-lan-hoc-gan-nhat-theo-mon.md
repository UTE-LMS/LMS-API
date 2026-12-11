# ADR 0021 — Tính PI theo lần học gần nhất theo môn và theo thế hệ CLO của lần học đó

- **Trạng thái:** ĐÃ CHỐT theo yêu cầu của sinh viên (`minhat5`) ngày 2026-12-11; đặc tả chi tiết: `doc/dac-ta-tinh-pi-theo-lan-hoc-gan-nhat-va-the-he-clo.md`.
- **Ngày:** 2026-12-11
- **Liên quan:** `ProgramOutcomeCalculationEngine`, `CourseCloCalculationEngine`, `CalculationServiceImpl`, ADR 0011 (PI suy ra từ CLO), ADR 0014 (đo lường 4 cấp độ, `LATEST`), ADR 0017 (tách import Đề cương khỏi ánh xạ CLO–PI), ADR 0018 (so sánh học kỳ bằng `sortOrder`), ADR 0019 (gộp import CLO + chương), `doc/dac-ta-thay-doi-nghiep-vu-va-phuong-an-tinh-clo.md` §4.4–§4.6.

## 1. Bối cảnh

1. Lớp học lại dùng đề cương hiện hành, không gán lại đề cương cũ đã hết hạn (bài kiểm tra và chương của hai đề cương khác nhau). Mỗi đề cương sinh ra tập CLO riêng với `_id` riêng.
2. ADR 0014 đã chốt tính PI từ lần học gần nhất (`LATEST`), nhưng engine cũ chọn "mới nhất" theo khóa `(sinh viên, cloId)`. Khóa này chỉ đúng khi học lại dùng cùng đề cương; khi học lại bằng đề cương mới, kết quả hai thế hệ rơi vào hai khóa khác nhau và bị cộng cả hai vào một PI — con số không tương ứng với bất kỳ lần học thực tế nào (ví dụ ở đặc tả tính tay: đúng theo thế hệ mới là 0,74, cách cộng cả hai cho 0,67).
3. `completeness.requiredCount` cũ đếm toàn bộ link của PI, nên sinh viên chỉ học một thế hệ luôn bị báo thiếu vì thế hệ còn lại.

## 2. Quyết định

1. **Chọn lần học theo môn trước khi tính PI.** Với mỗi cặp `(sinh viên, học phần)` trong phạm vi lần chạy, chọn đúng một lần học có `(termId, sectionId)` mới nhất (thứ tự học kỳ theo `terms.sortOrder` như ADR 0018, tie-break cùng kỳ bằng `sectionId`). Môn của một kết quả CLO được suy từ `clos.courseId` vì `student_results` cấp CLO chỉ mang `syllabusId`/`sectionId`/`termId`.
2. **Chỉ dùng thế hệ CLO của lần học được chọn.** PI chỉ xét các `clo_pi_links` `VERIFIED` có `programVersionId` của sinh viên, `syllabusId` = đề cương của lần học được chọn, `cloId` có kết quả CLO `COMPUTED` trong lần học đó. Link của đề cương cũ `ARCHIVED` vẫn hợp lệ cho sinh viên chưa học lại. Công thức chuẩn hóa giữ nguyên.
3. **Không fallback điểm cũ.** Nếu lần học gần nhất chỉ `INSUFFICIENT_DATA` thì môn đó không đóng góp vào PI lần này (`availableCount = 0` đối với môn đó). `requiredCount` đếm link của thế hệ mới nhất (kể cả khi thiếu dữ liệu) chứ không đếm link của thế hệ đã bị thay thế. Logging cảnh báo độ phủ khi syllabus đã chọn chưa có link `VERIFIED` nào trong CTĐT của sinh viên; tín hiệu máy đọc được là `INSUFFICIENT_DATA` + `completeness`.
4. Học lại, học cải thiện và học trễ dùng chung quy tắc trên. Lớp mới luôn dùng đề cương hiện hành; kết quả các lần học cũ vẫn giữ nguyên ở cấp 1–2 để truy vết.

## 3. Phương án đã cân nhắc

| Phương án | Lý do không chọn / chọn |
|---|---|
| Giữ khóa cũ `(studentId, cloId)` | Cộng cả hai thế hệ khi học lại đổi đề cương — sai nguyên tắc `LATEST` đã chốt |
| Gán đề cương cũ vào lớp học lại | Bài kiểm tra/chương của hai đề cương khác nhau; ép dùng lại khung cũ là sai thực tế |
| Ánh xạ theo mã CLO giữa hai thế hệ | Mã trùng nhau không bảo đảm cùng nội dung; tự suy ánh xạ vi phạm bất biến không bịa ánh xạ |
| Gộp theo `(sinh viên, môn)` rồi lọc link theo syllabus của lần học đã chọn | **Chọn** — khớp nghiệp vụ, dùng lại trường đã có sẵn, không đổi schema |

## 4. Hệ quả

- Cần import riêng liên kết CLO–PI `VERIFIED` cho mỗi đề cương mới trong cùng `programVersionId` (luồng `CloPiLinkController` đã có); thiếu thì đóng góp của môn bị thiếu và có cảnh báo độ phủ/log, tuyệt đối không tự suy theo mã CLO.
- `CalculationAndReportIntegrationTest` và bộ test đo lường hiện có vẫn pass; thêm `ProgramOutcomeCalculationEngineTest` (AC-PI-01…06) bao phủ học lại cùng đề cương, học lại đổi đề cương (cùng run có cả hai thế hệ), học trễ, thiếu dữ liệu không fallback, thiếu link.
- Phạm vi `SECTION` chỉ phản ánh các lớp trong run như trước; muốn PI toàn trình phải chạy `COHORT`/`PROGRAM` đủ môn.
- Chưa thêm trường `warnings` vào `CalculationRunResponse` trong đợt này (tránh đổi schema/API khi chưa có nhu cầu UI); nếu UI cần hiển thị cảnh báo độ phủ, bổ sung bằng thay đổi riêng kèm test API.
- Điểm mở O1–O3 trong đặc tả (fallback khi thiếu dữ liệu, báo cáo lịch sử đa thế hệ, thời điểm duyệt link) chờ Khoa/GVHD xác nhận; đề xuất hiện tại là không fallback.

## 5. Kiểm chứng

- `./mvnw test "-Dtest=ProgramOutcomeCalculationEngineTest,CalculationAndReportIntegrationTest"`: 8/8 pass.
- `./mvnw verify` (toàn bộ test + Spotless/Spotbugs/CPD/JaCoCo): BUILD SUCCESS trên cây đã tạm tách file `ExistingSectionFiller.java` có sẵn trong working tree (file đó sau đó đã được khôi phục nguyên trạng; 3 cảnh báo SpotBugs thuộc file đó, không thuộc thay đổi này).
