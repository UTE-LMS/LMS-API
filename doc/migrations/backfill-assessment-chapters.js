// ============================================================================
// Migration: Backfill assessments.chapterIds cho bài kiểm tra cũ (trước khi có
// tính năng chương). Rule Overlap (chốt 2026-12-10): gắn mọi chương của cùng
// đề cương có giao nhau với tập CLO xuất hiện trong items của bài kiểm tra,
// tức chapter.cloIds ∩ itemCloIds != rỗng. Bài được gán nhưng chưa bao phủ đủ
// CLO của chương sẽ bị AssessmentChapterCoverageEvaluator cảnh báo
// (covered=false, missingCloCodes), không chặn lưu.
//
// Phạm vi: CHỈ bài thuộc đề cương đã có syllabus_chapters. Đề cương chưa có
// chương nào được liệt kê ở báo cáo cuối, chapterIds giữ nguyên rỗng; khi đề
// cương được import lại kèm chương (ADR 0019) thì chạy lại script này.
// Idempotent: bài đã có chapterIds (rỗng bị coi là chưa gán) ... bài đã có
// chapterIds không rỗng được giữ nguyên, chạy lại nhiều lần không đổi.
//
// Chạy:
//   mongosh "mongodb://localhost:27018/learning_outcomes?directConnection=true" \
//     doc/migrations/backfill-assessment-chapters.js
//   Biến môi trường:
//     LMS_DB_NAME            tên DB (mặc định learning_outcomes)
//     BACKFILL_DRY_RUN=1     chỉ in kế hoạch, không ghi (mặc định ghi thật)
// ============================================================================

const dbName =
  (typeof process !== 'undefined' && process.env.LMS_DB_NAME) ||
  (typeof LMS_DB_NAME !== 'undefined' ? LMS_DB_NAME : 'learning_outcomes');
const DRY_RUN =
  typeof process !== 'undefined' &&
  process.env.BACKFILL_DRY_RUN === '1';
const d = db.getSiblingDB(dbName);

function itemCloIds(assessment) {
  const ids = new Set();
  (assessment.items || []).forEach(function (item) {
    (item.outcomeMappings || []).forEach(function (m) {
      if (m.cloId != null) ids.add(String(m.cloId));
    });
  });
  return ids;
}

// ----- Nạp chương theo đề cương (sắp xếp theo code) -----
const chaptersBySyllabus = new Map();
d.syllabus_chapters.find({}).forEach(function (ch) {
  const key = String(ch.syllabusId);
  if (!chaptersBySyllabus.has(key)) chaptersBySyllabus.set(key, []);
  chaptersBySyllabus.get(key).push({
    id: ch._id,
    code: ch.code,
    cloIds: (ch.cloIds || []).map(String),
  });
});
chaptersBySyllabus.forEach(function (list) {
  list.sort(function (a, b) {
    return String(a.code).localeCompare(String(b.code));
  });
});
const syllabusIdsWithChapters = new Set(chaptersBySyllabus.keys());

const cloCodeById = new Map();
d.clos.find({}, { code: 1 }).forEach(function (clo) {
  cloCodeById.set(String(clo._id), clo.code);
});

let scanned = 0;
let updated = 0;
let planned = [];
const skipped = {
  alreadyAssigned: 0,
  noChaptersInSyllabus: 0,
  noItems: 0,
  noOverlap: 0,
};
const syllabusWithoutChapters = new Map(); // syllabusId -> count assessments bo qua

d.assessments.find({}).forEach(function (a) {
  scanned++;
  const syllabusKey = String(a.syllabusId);
  const existing = a.chapterIds || [];
  if (existing.length > 0) {
    skipped.alreadyAssigned++;
    return;
  }
  const chapters = chaptersBySyllabus.get(syllabusKey);
  if (!chapters || chapters.length === 0) {
    skipped.noChaptersInSyllabus++;
    syllabusWithoutChapters.set(
      syllabusKey,
      (syllabusWithoutChapters.get(syllabusKey) || 0) + 1
    );
    return;
  }
  const clos = itemCloIds(a);
  if (clos.size === 0) {
    skipped.noItems++;
    return;
  }
  const matched = chapters.filter(function (ch) {
    return ch.cloIds.some(function (id) {
      return clos.has(id);
    });
  });
  if (matched.length === 0) {
    skipped.noOverlap++;
    return;
  }
  const chapterIds = matched.map(function (ch) {
    return ch.id;
  });
  planned.push({
    assessmentId: a._id,
    code: a.code,
    syllabusId: syllabusKey,
    sectionId: a.sectionId != null ? String(a.sectionId) : null,
    chapterCodes: matched.map(function (ch) {
      return ch.code;
    }),
    chapterIds: chapterIds,
    missingCloCodes: matched
      .reduce(function (acc, ch) {
        ch.cloIds.forEach(function (id) {
          if (!clos.has(id)) acc.add(cloCodeById.get(id) || id);
        });
        return acc;
      }, new Set()),
  });
  void chapterIds;
});

// ----- Ghi (trừ dry-run) -----
const STILL_UNASSIGNED = {
  $or: [{ chapterIds: { $exists: false } }, { chapterIds: null }, { chapterIds: { $size: 0 } }],
};
planned.forEach(function (p) {
  if (!DRY_RUN) {
    d.assessments.updateOne(
      { _id: p.assessmentId, $and: [STILL_UNASSIGNED] },
      {
        $set: {
          chapterIds: p.chapterIds.map(function (id) {
            return typeof id === 'string' ? ObjectId(id) : id;
          }),
          updatedAt: new Date(),
        },
      }
    );
  }
  updated++;
  const missing =
    p.missingCloCodes.size > 0
      ? ' | THIEU CLO: ' + [...p.missingCloCodes].sort().join(',')
      : ' | du CLO';
  print(
    '  ' +
      p.code +
      ' [' +
      p.syllabusId.slice(0, 8) +
      '] -> [' +
      p.chapterCodes.join(',') +
      ']' +
      missing
  );
});

// ----- Báo cáo chương chưa được bài kiểm tra nào của lớp bao phủ -----
// union chapterIds sau backfill (kế hoạch hợp nhất với giá trị sẵn có)
const assignedBySection = new Map(); // sectionId -> { syllabusId, codes:Set }
d.assessments.find({ sectionId: { $ne: null } }, { syllabusId: 1, sectionId: 1, chapterIds: 1, items: 1 }).forEach(function (a) {
  const sectionKey = String(a.sectionId);
  if (!assignedBySection.has(sectionKey)) {
    assignedBySection.set(sectionKey, {
      syllabusId: String(a.syllabusId),
      codes: new Set(),
    });
  }
  const entry = assignedBySection.get(sectionKey);
  const ids = new Set((a.chapterIds || []).map(String));
  // hợp nhất kế hoạch trong dry-run (hoặc khi update chưa áp dụng)
  const plan = planned.find(function (p) {
    return String(p.assessmentId) === String(a._id);
  });
  if (plan) {
    plan.chapterIds.forEach(function (id) {
      ids.add(String(id));
    });
  }
  const chapters = chaptersBySyllabus.get(String(a.syllabusId)) || [];
  ids.forEach(function (id) {
    const ch = chapters.find(function (c) {
      return String(c.id) === id;
    });
    if (ch) entry.codes.add(ch.code);
  });
});
let sectionsWithUncovered = 0;
assignedBySection.forEach(function (entry, sectionId) {
  const chapters = chaptersBySyllabus.get(entry.syllabusId) || [];
  const uncovered = chapters
    .map(function (c) {
      return c.code;
    })
    .filter(function (code) {
      return !entry.codes.has(code);
    });
  if (uncovered.length > 0) {
    sectionsWithUncovered++;
    print(
      '  [CHUA BAO PHU] lop ' +
        sectionId +
        ' syllabus ' +
        entry.syllabusId.slice(0, 8) +
        ': ' +
        uncovered.join(', ') +
        ' (da gan: ' +
        ([...entry.codes].sort().join(', ') || '(khong co)') +
        ')'
    );
  }
});

print('Migration ' + (DRY_RUN ? '(DRY-RUN, khong ghi) ' : '') + 'tren DB ' + dbName + ':');
print('  - Tong so bai da quet: ' + scanned);
print('  - Da gan chapterIds: ' + updated);
print('  - Bo qua (da co chapterIds): ' + skipped.alreadyAssigned);
print('  - Bo qua (khong co items/CLO): ' + skipped.noItems);
print('  - Bo qua (khong giao CLO voi chuong nao): ' + skipped.noOverlap);
print(
  '  - Bo qua (de cuong chua co chuong nao): ' +
    skipped.noChaptersInSyllabus +
    ' bai, ' +
    syllabusWithoutChapters.size +
    ' de cuong'
);
if (syllabusWithoutChapters.size > 0) {
  print('  De cuong chua co chuong (syllabusId[8 ky tu dau] -> so bai):');
  [...syllabusWithoutChapters.entries()]
    .sort(function (x, y) {
      return y[1] - x[1];
    })
    .forEach(function (e) {
      print('    ' + e[0].slice(0, 8) + ' -> ' + e[1] + ' bai');
    });
}
print('  - Lop co chuong chua bao phu: ' + sectionsWithUncovered);
