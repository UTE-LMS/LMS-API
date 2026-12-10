// ============================================================================
// Migration: Tạo syllabus_chapters cho đề cương chưa có chương nào, dựa trên
// file doc/data/chapters_fintech/chapters_<COURSECODE>.xlsx (đã trích xuất
// sẵn thành chapters-by-course.json cùng thư mục khi chạy lần đầu: nếu file
// JSON không tồn tại, script dừng lại và in hướng dẫn trích xuất bằng Python).
//
// Rule (chốt theo ADR 0019 + yêu cầu 2026-12-10): mỗi chương -> cloIds tra từ
// clos của CÙNG syllabusId theo cloCodes trong file (upper-case). Chương nào
// có CLO không tồn tại trong đề cương -> bỏ qua CLO đó và báo cáo; chương
// không còn CLO nào -> bỏ qua chương và báo cáo. Syllabus đã có chương ->
// giữ nguyên, không đụng (kể cả khi nội dung file khác DB).
//
// Sau migration này chạy tiếp doc/migrations/backfill-assessment-chapters.js
// để gán chapterIds (rule Overlap) cho assessments của các syllabus vừa có
// chương.
//
// Chạy:
//   mongosh "mongodb://localhost:27018/learning_outcomes?directConnection=true" \
//     doc/migrations/seed-chapters-from-fintech-files.js
// Biến môi trường:
//   LMS_DB_NAME            tên DB (mặc định learning_outcomes)
//   CHAPTERS_JSON_PATH     đường dẫn file JSON trích xuất chương
//                          (mặc định cùng thư mục script: chapters-by-course.json)
//   SEED_DRY_RUN=1         chỉ in kế hoạch, không ghi
// ============================================================================

const fs = require('fs');
const path = require('path');

const dbName =
  (typeof process !== 'undefined' && process.env.LMS_DB_NAME) ||
  (typeof LMS_DB_NAME !== 'undefined' ? LMS_DB_NAME : 'learning_outcomes');
const DRY_RUN = typeof process !== 'undefined' && process.env.SEED_DRY_RUN === '1';
const jsonPath =
  (typeof process !== 'undefined' && process.env.CHAPTERS_JSON_PATH) ||
  path.join(__dirname, 'chapters-by-course.json');

if (!fs.existsSync(jsonPath)) {
  print('KHONG TIM THAY file JSON: ' + jsonPath);
  print('Hay trich xuat tu doc/data/chapters_fintech/*.xlsx bang Python (openpyxl),');
  print('ghi JSON dang { "<COURSECODE>": [{code,title,description,cloCodes}] } vao duong dan tren.');
  throw new Error('Missing chapters JSON: ' + jsonPath);
}
const data = JSON.parse(fs.readFileSync(jsonPath, 'utf8'));

const d = db.getSiblingDB(dbName);

const courseByCode = new Map();
d.courses.find({}, { code: 1 }).forEach(function (c) {
  courseByCode.set(String(c.code).toUpperCase(), c._id);
});
const syllabusByCourseId = new Map();
d.syllabi.find({}, { courseId: 1 }).forEach(function (s) {
  syllabusByCourseId.set(String(s.courseId), s._id);
});
const cloIdBySyllabusAndCode = new Map(); // syllabusId -> Map(CODE -> ObjectId)
d.clos.find({}, { syllabusId: 1, code: 1 }).forEach(function (clo) {
  const key = String(clo.syllabusId);
  if (!cloIdBySyllabusAndCode.has(key)) cloIdBySyllabusAndCode.set(key, new Map());
  cloIdBySyllabusAndCode.get(key).set(String(clo.code).toUpperCase(), clo._id);
});
const existingChapterCount = new Map();
d.syllabus_chapters.find({}, { syllabusId: 1 }).forEach(function (ch) {
  const key = String(ch.syllabusId);
  existingChapterCount.set(key, (existingChapterCount.get(key) || 0) + 1);
});

let createdChapters = 0;
let skippedSyllabusWithChapters = 0;
const reportMissingSyllabus = [];
const reportDroppedClos = [];
const reportSkippedChapters = [];
const now = new Date();

Object.keys(data)
  .sort()
  .forEach(function (courseCode) {
    const courseId = courseByCode.get(courseCode);
    const syllabusId = courseId ? syllabusByCourseId.get(String(courseId)) : null;
    if (!syllabusId) {
      reportMissingSyllabus.push(courseCode + ' (course=' + (courseId ? 'co' : 'KHONG') + ')');
      return;
    }
    if ((existingChapterCount.get(String(syllabusId)) || 0) > 0) {
      skippedSyllabusWithChapters++;
      return;
    }
    const cloMap = cloIdBySyllabusAndCode.get(String(syllabusId)) || new Map();
    data[courseCode].forEach(function (ch) {
      const cloIds = [];
      const dropped = [];
      (ch.cloCodes || []).forEach(function (code) {
        const id = cloMap.get(String(code).toUpperCase());
        if (id) cloIds.push(id);
        else dropped.push(code);
      });
      if (dropped.length > 0) {
        reportDroppedClos.push(courseCode + ' ' + ch.code + ': ' + dropped.join(','));
      }
      if (cloIds.length === 0) {
        reportSkippedChapters.push(courseCode + ' ' + ch.code + ' (khong con CLO hop le)');
        return;
      }
      if (!DRY_RUN) {
        d.syllabus_chapters.insertOne({
          syllabusId: syllabusId,
          code: ch.code,
          title: ch.title,
          description: ch.description || null,
          cloIds: cloIds,
          createdAt: now,
          updatedAt: now,
        });
      }
      existingChapterCount.set(
        String(syllabusId),
        (existingChapterCount.get(String(syllabusId)) || 0) + 1
      );
      createdChapters++;
    });
    print(
      '  ' +
        courseCode +
        ' [' +
        String(syllabusId).slice(0, 8) +
        '] -> ' +
        data[courseCode].length +
        ' chuong tu file'
    );
  });

print('Seed chapters ' + (DRY_RUN ? '(DRY-RUN, khong ghi) ' : '') + 'tren DB ' + dbName + ':');
print('  - Chuong da tao: ' + createdChapters);
print('  - Syllabus da co chuong (giu nguyen): ' + skippedSyllabusWithChapters);
print('  - Course trong file nhung chua co syllabus trong DB: ' + reportMissingSyllabus.length);
reportMissingSyllabus.forEach(function (s) {
  print('    ' + s);
});
print('  - CLO bi bo qua (khong ton tai trong de cuong): ' + reportDroppedClos.length);
reportDroppedClos.forEach(function (s) {
  print('    ' + s);
});
print('  - Chuong bi bo qua (khong con CLO hop le): ' + reportSkippedChapters.length);
reportSkippedChapters.forEach(function (s) {
  print('    ' + s);
});
