# ADR 0020 — Backfill `chapterIds` cho bài kiểm tra cũ và cảnh báo chương chưa bao phủ cấp lớp

- **Trạng thái:** ĐÃ CHỐT theo yêu cầu của sinh viên trong phiên làm việc ngày 2026-12-10.
- **Ngày:** 2026-12-10
- **Liên quan:** `Assessment`, `SyllabusChapter`, `AssessmentChapterCoverageEvaluator`, `AssessmentAlignmentServiceImpl`, `doc/migrations/backfill-assessment-chapters.js`, ADR 0019.

## 1. Bối cảnh

1. Tính năng chương (`syllabus_chapters`, `Assessment.chapterIds`) được bổ sung sau khi phần lớn bài kiểm tra đã tồn tại trong DB. Các bài cũ có `chapterIds` rỗng/thiếu trường, nên `AssessmentChapterCoverageEvaluator` (quy tắc Superset) trả `covered=true` với danh sách rỗng — không phản ánh được bài thuộc chương nào và không phát hiện được chương nào của đề cương chưa từng được kiểm tra.
2. Đo DB local 2026-12-10: 706 `assessments` (705 chưa gán chương, 1 đã gán tay), 21 `syllabus_chapters` thuộc 3 đề cương. 689 bài thuộc 44 đề cương chưa có chương nào (chương chỉ mới được nhập qua ADR 0019).

## 2. Quyết định

1. **Backfill bằng migration script `doc/migrations/backfill-assessment-chapters.js`** (pattern giống `migrate-roles-dean-vicedean.js`, idempotent, hỗ trợ `BACKFILL_DRY_RUN=1`):
   - Rule **Overlap**: gắn mọi chương cùng `syllabusId` có `chapter.cloIds ∩ itemCloIds ≠ ∅`, trong đó `itemCloIds` là tập CLO xuất hiện trong `items[].outcomeMappings[]` của bài. Chương được gắn nhưng bài chưa hỏi đủ CLO của chương sẽ bị evaluator cảnh báo `covered=false` + `missingCloCodes` (không chặn lưu, không sửa `items`/`cloWeights`/điểm).
   - Chỉ xử lý bài thuộc đề cương đã có `syllabus_chapters`; bài đã có `chapterIds` không rỗng giữ nguyên; đề cương chưa có chương được liệt kê trong báo cáo của script, `chapterIds` giữ nguyên rỗng (chạy lại script này sau khi đề cương được re-import kèm chương).
   - Ghi bằng `$set: { chapterIds, updatedAt }` với guard `$or: [missing, null, size 0]` nên không ghi đè giá trị giảng viên đã gán tay nếu script chạy lại.
2. **Không tự suy `chapterIds` khi tạo mới.** `AssessmentServiceImpl.newAssessment()` và luồng import giữ nguyên hành vi cũ (chưa khai báo = rỗng; sao chép từ `templateId` nếu có). Bài tạo mới do giảng viên tự gắn chương như hiện tại.
3. **Bổ sung cảnh báo cấp lớp ở `GET /api/v1/sections/{sectionId}/assessment-alignment`:**
   - `AssessmentAlignmentResponse` thêm `uncoveredChapters` (`ChapterBrief{id, code, title, cloCodes}`) và `uncoveredChapterCount`: các chương của đề cương chưa có bài kiểm tra nào của lớp gắn vào, chỉ xét chương đã gán ít nhất 1 CLO.
   - Mã cảnh báo mới `CHAPTER_NOT_COVERED` chỉ gắn cho CLO thuộc chương chưa bao phủ (không gắn tràn mọi CLO, để `cloWithWarningCount` giữ đúng ngữ nghĩa).
   - Đề cương chưa có chương nào → `uncoveredChapters=[]`, không cảnh báo giả tạo.

## 3. Hệ quả

- DB local: 16 bài thuộc đề cương `6b07083c…` được gán chương (trên 17 bài có chương sau backfill, gồm 1 bài gán tay trước đó). Trong 16 bài này, `QZ1` thiếu `CLO3`, `TH1` thiếu `CLO2` theo chương đã gắn (cảnh báo Superset), `GK`/`CK` bao phủ đủ.
- Lớp `6b05b67d…` (đề cương `6b05ae39…`, 8 chương, 1 bài `Chapter1` DRAFT chưa có `items`) chưa bao phủ `CH2`–`CH8` — đây là lớp duy nhất báo `CHAPTER_NOT_COVERED` sau backfill.
- 689 bài thuộc 44 đề cương chưa có chương vẫn `chapterIds` rỗng cho đến khi các đề cương đó được import lại theo ADR 0019; khi đó chạy lại `doc/migrations/backfill-assessment-chapters.js`.

## 4. Bổ sung cùng ngày 2026-12-10 — Seed chương từ file Fintech

Theo yêu cầu "gán hết chương cho các đề cương chưa có chương nào dựa vào các file trong `doc/data/chapters_fintech`":

- Script mới `doc/migrations/seed-chapters-from-fintech-files.js` + dữ liệu trích xuất `doc/migrations/chapters-by-course.json` (từ 51 file `chapters_<COURSECODE>.xlsx`, sheet `Template`, cột `code,title,description,cloCodes`). Mỗi chương được tra `cloIds` từ `clos` cùng `syllabusId` theo mã; CLO không tồn tại trong đề cương bị bỏ qua và báo cáo (lần chạy thật: 0 trường hợp); chương không còn CLO nào bị bỏ qua (0 trường hợp); syllabus đã có chương giữ nguyên (3 syllabus).
- Kết quả DB local: tạo **279 chương** cho 43 syllabus (tổng `syllabus_chapters` 21 → 300); 0/46 syllabus thiếu chương. 5 course trong file chưa có syllabus trong DB (`BPLA131808`, `ENIN220210`, `INTE421010`, `POMA331107` chưa có course; `PRSK320705` có course nhưng chưa có syllabus) — không tạo dữ liệu giả, chỉ báo cáo.
- Chạy lại `backfill-assessment-chapters.js`: gán thêm 688 bài → **705/706 assessments có `chapterIds`**. Bài còn lại `ITEST-7F902E74BC-AS-14` thuộc syllabus test `6b08a891…` không có CLO/chương nào trong DB (dữ liệu integration test sót), giữ nguyên rỗng.
- Dump chia sẻ `data/lms-data.archive.gz` được làm mới sau thay đổi này (xem `data/README.md`).
