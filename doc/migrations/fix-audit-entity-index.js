// ============================================================================
// Migration: đổi chỉ mục audit_logs từ { entity.collection, entity.id, at }
// sang { entity.collection, entity._id, at } (TD-34).
// Lý do: Spring Data lưu AuditEntity.id thành entity._id, nên khóa entity.id
// của chỉ mục cũ luôn rỗng; lọc theo entityId phải quét mọi nhật ký của cả
// collection. Chỉ đổi chỉ mục, KHÔNG sửa bản ghi nhật ký nào.
//
// Khi nào chạy: CSDL dựng bằng database_import.js trước khi đổi, hoặc CSDL vừa
// nạp lại từ bản dump cũ (dump mang theo chỉ mục cũ). CSDL dựng mới không cần.
// Tạo chỉ mục mới trước rồi mới xóa chỉ mục cũ. Idempotent: chạy lại không lỗi.
//
// Chạy:
//   mongosh "mongodb://localhost:27017/?replicaSet=rs0" \
//     --file doc/migrations/fix-audit-entity-index.js
//   Biến môi trường: LOMS_DB = tên DB (mặc định learning_outcomes)
// ============================================================================

const dbName =
  (typeof process !== 'undefined' && process.env.LOMS_DB) || 'learning_outcomes';
const d = db.getSiblingDB(dbName);

if (!d.getCollectionNames().includes('audit_logs')) {
  throw new Error('DB ' + dbName + ' không có audit_logs; kiểm tra lại LOMS_DB.');
}

d.audit_logs.createIndex({ 'entity.collection': 1, 'entity._id': 1, at: -1 });

// Tìm theo khóa thay vì theo tên, vì tên chỉ mục có thể khác nhau giữa các CSDL.
const obsolete = d.audit_logs.getIndexes().filter(function (ix) {
  return 'entity.id' in ix.key;
});
obsolete.forEach(function (ix) {
  d.audit_logs.dropIndex(ix.name);
});

print('Migration hoàn tất trên DB ' + dbName + ':');
print('  - Đã xóa chỉ mục cũ: ' + (obsolete.map(function (ix) { return ix.name; }).join(', ') || 'không có'));
print('  - Chỉ mục hiện tại: ' + d.audit_logs.getIndexes().map(function (ix) { return ix.name; }).join(', '));
