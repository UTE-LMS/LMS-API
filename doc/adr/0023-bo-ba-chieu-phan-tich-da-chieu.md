# ADR 0023 — Bỏ 3 chiều phân tích đa chiều (`COHORT`, `ASSESSMENT_COMPONENT`, `CURRICULUM_CLASSIFICATION`)

- **Trạng thái:** Đã chốt & triển khai
- **Ngày:** 2026-12-15
- **Người đề xuất:** minhat5

## Bối cảnh

Hệ thống báo cáo phân tích đa chiều (F07 / US-36) ban đầu hỗ trợ 7 chiều `AnalyticsDimension`: `TIME_TERM`, `COURSE_SECTIONS`, `COHORT`, `ASSESSMENT_COMPONENT`, `CURRICULUM_CLASSIFICATION`, `COURSE_LECTURER`, `STUDENT`. Trong quá trình rà soát nghiệp vụ, nhóm quyết định tinh giản để tập trung vào 4 chiều phân tích cốt lõi phục vụ theo dõi học kỳ, lớp học phần, giảng viên và sinh viên, đồng thời loại bỏ các chiều trùng lặp/không còn nhu cầu (`COHORT`, thành phần bài đánh giá `ASSESSMENT_COMPONENT`, phân loại CTĐT `CURRICULUM_CLASSIFICATION`).

## Quyết định

1. **Gỡ 3 giá trị khỏi `AnalyticsDimension`**, chỉ giữ lại 4 chiều:
   - `TIME_TERM`
   - `COURSE_SECTIONS`
   - `COURSE_LECTURER`
   - `STUDENT`
2. **Xóa các lớp và enum không còn sử dụng:**
   - `enums/CurriculumClassificationType.java`
   - `service/impl/CohortAnalyticsBuilder.java`
   - `service/impl/CohortAnalyticsSupport.java`
   - `service/impl/AssessmentComponentAnalyticsBuilder.java`
   - `service/impl/CurriculumClassificationAnalyticsBuilder.java`
3. **Tinh giản DTO yêu cầu và lớp hỗ trợ:**
   - Gỡ `assessmentTypes` và `classificationType` khỏi `AnalyticsQueryRequest` (giữ `cohorts` do vẫn phục vụ lọc ở chiều `STUDENT`).
   - Dọn các hàm helper/repository không còn dùng trong `AnalyticsMatrixSupport` (`buildCloToCourseMapByIds`, `buildStudentToCohortMapByIds`, `buildAssessmentTypeMapByIds`, `cloRepository`, `assessmentRepository`, `studentRepository`) và các nhánh kiểm tra phạm vi/chọn run tương ứng trong `AnalyticsScopeResolver`.
4. **Hành vi API:**
   - Truy vấn `GET /api/v1/reports/analytics` hoặc `/export` với `dimension` thuộc `COHORT`, `ASSESSMENT_COMPONENT`, `CURRICULUM_CLASSIFICATION` sẽ bị Spring binding/validation từ chối với mã `400 Bad Request` (được kiểm tra bởi `testRemovedDimensionsReturnBadRequest` trong `AnalyticsControllerIntegrationTest`).
   - Không thay đổi schema MongoDB hay collection nào.

## Hệ quả

- **Tích cực:** Mã nguồn phân tích đa chiều gọn hơn, ít phụ thuộc chéo hơn, dễ đọc hiểu và dễ bảo vệ vấn đáp; tài liệu thiết kế/đặc tả/cam kết đồng bộ theo 4 chiều thực tế.
- **Cần đồng bộ:**
  - Frontend (`LMS-UI`) cần gỡ 3 tùy chọn/tab chiều phân tích cũ (`COHORT`, `ASSESSMENT_COMPONENT`, `CURRICULUM_CLASSIFICATION`) và ngừng gửi các tham số `assessmentTypes`, `classificationType`.
