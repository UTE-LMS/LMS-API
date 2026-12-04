// ============================================================================
// Migration: Chuyển đổi 4 vai trò sang ADMIN / DEAN / VICE_DEAN / LECTURER
// Chạy doc/database_import.js trước (cập nhật collMod validator cho phép DEAN/VICE_DEAN),
// sau đó chạy script migration này. Idempotent: chạy lại nhiều lần không gây lỗi.
// ============================================================================

const dbName =
  (typeof process !== 'undefined' && process.env.LOMS_DB)
  || (typeof LMS_DB_NAME !== 'undefined' ? LMS_DB_NAME : 'learning_outcomes');
const d = db.getSiblingDB(dbName);

// 1. Xóa hẳn các tài khoản mang vai trò QA (quyết định đã chốt của nhóm)
const qaUsers = d.users.find({ roles: 'QA' }, { _id: 1, username: 1, roles: 1 }).toArray();
let deletedQa = 0;
if (qaUsers.length > 0) {
  const res = d.users.deleteMany({ roles: 'QA' });
  deletedQa = res.deletedCount || 0;
}

// 2. Chuyển toàn bộ tài khoản có vai trò PROGRAM_MANAGER sang DEAN và tăng tokenVersion
let migratedPm = 0;
d.users.find({ roles: 'PROGRAM_MANAGER' }).forEach(function (user) {
  const updatedRoles = [];
  (user.roles || []).forEach(function (r) {
    const mapped = (r === 'PROGRAM_MANAGER') ? 'DEAN' : r;
    if (updatedRoles.indexOf(mapped) === -1) {
      updatedRoles.push(mapped);
    }
  });
  d.users.updateOne(
    { _id: user._id },
    {
      $set: { roles: updatedRoles, updatedAt: new Date() },
      $inc: { tokenVersion: 1 }
    }
  );
  migratedPm++;
});

// 3. Khởi tạo assignedLecturerIds: [] cho các courses cũ chưa có trường này
const courseRes = d.courses.updateMany(
  { assignedLecturerIds: { $exists: false } },
  { $set: { assignedLecturerIds: [] } }
);

print('Migration hoan tat trên DB ' + dbName + ':');
print('  - Da xoa tai khoan QA: ' + deletedQa);
print('  - Da chuyen PROGRAM_MANAGER -> DEAN: ' + migratedPm);
print('  - Da khoi tao courses.assignedLecturerIds: ' + (courseRes.modifiedCount || 0));
