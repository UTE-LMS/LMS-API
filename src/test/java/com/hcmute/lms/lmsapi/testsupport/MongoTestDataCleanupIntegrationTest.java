package com.hcmute.lms.lmsapi.testsupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hcmute.lms.lmsapi.document.AuditEntity;
import com.hcmute.lms.lmsapi.document.AuditLog;
import com.hcmute.lms.lmsapi.document.Faculty;
import com.hcmute.lms.lmsapi.document.Term;
import com.hcmute.lms.lmsapi.enums.AuditAction;
import com.hcmute.lms.lmsapi.enums.TermStatus;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import java.time.Instant;
import java.util.UUID;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

@DisplayName("MongoTestDataCleanup: Tự động dọn dữ liệu test và bảo toàn dữ liệu có sẵn")
class MongoTestDataCleanupIntegrationTest extends IntegrationTestBase {

  @Autowired private MongoTestInsertTracker insertTracker;
  @Autowired private MongoDatabaseFactory mongoDatabaseFactory;

  @Value("${spring.mongodb.uri}")
  private String mongoUri;

  @Test
  @DisplayName("Xóa mọi bản ghi tạo mới trong test nhưng giữ nguyên 100% dữ liệu có sẵn trước đó")
  void cleansUpTestInsertsAndUpsertsWithoutTouchingPreExistingData() {
    MongoDatabase appDb = mongoDatabaseFactory.getMongoDatabase();
    String dbName = appDb.getName();
    String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();

    ObjectId preExistingTermId = new ObjectId();
    String preExistingTermCode = "PRE_EXISTING_" + suffix;

    try (MongoClient externalClient = MongoClients.create(mongoUri)) {
      MongoDatabase externalDb = externalClient.getDatabase(dbName);
      externalDb
          .getCollection("terms")
          .insertOne(
              new Document("_id", preExistingTermId)
                  .append("code", preExistingTermCode)
                  .append("academicYear", "2025-2026")
                  .append("status", TermStatus.OPEN.name()));

      try {
        // 1. Insert qua MongoTemplate với mã tùy ý (không theo tiền tố ITEST-)
        Term insertedTerm =
            mongo()
                .insert(
                    Term.builder()
                        .code("CUSTOM_INS_" + suffix)
                        .academicYear("2025-2026")
                        .status(TermStatus.OPEN)
                        .build());

        // 2. Save qua MongoTemplate (AuditLog không nằm trong whitelist cleanup cũ)
        AuditLog savedAudit =
            mongo()
                .save(
                    AuditLog.builder()
                        .action(AuditAction.CREATE)
                        .entity(new AuditEntity("terms", insertedTerm.getId()))
                        .at(Instant.now())
                        .reason("[DỮ LIỆU THỬ NGHIỆM] Kiểm tra cleanup")
                        .build());

        // 3. Upsert (update command tạo mới)
        String upsertCode = "CUSTOM_UPSERT_" + suffix;
        mongo()
            .upsert(
                Query.query(Criteria.where("code").is(upsertCode)),
                new Update().set("name", "[DỮ LIỆU THỬ NGHIỆM] Khoa upsert").set("isActive", true),
                Faculty.class);

        // 4. FindAndModify upsert tạo mới
        String famCode = "CUSTOM_FAM_" + suffix;
        Faculty famCreated =
            mongo()
                .findAndModify(
                    Query.query(Criteria.where("code").is(famCode)),
                    new Update()
                        .set("name", "[DỮ LIỆU THỬ NGHIỆM] Khoa findAndModify")
                        .set("isActive", true),
                    FindAndModifyOptions.options().upsert(true).returnNew(true),
                    Faculty.class);
        assertThat(famCreated).isNotNull();

        // 5. Cập nhật bản ghi có sẵn (không upsert) -> KHÔNG được phép đánh dấu để xóa
        mongo()
            .updateFirst(
                Query.query(Criteria.where("_id").is(preExistingTermId)),
                new Update().set("academicYear", "2025-2026-UPDATED"),
                Term.class);

        // 6. Thử insert trùng _id với bản ghi có sẵn -> lỗi DuplicateKeyException, KHÔNG xóa bản
        // có sẵn
        assertThatThrownBy(
                () ->
                    mongo()
                        .insert(
                            Term.builder()
                                .id(preExistingTermId.toHexString())
                                .code("DUP_" + suffix)
                                .academicYear("2025-2026")
                                .status(TermStatus.OPEN)
                                .build()))
            .isInstanceOf(DuplicateKeyException.class);

        // Chạy cleanup giống như sau @AfterEach
        insertTracker.cleanupMethodScope(appDb);

        // Toàn bộ bản ghi tạo trong test phải bị xóa sạch
        assertThat(mongo().findById(insertedTerm.getId(), Term.class)).isNull();
        assertThat(mongo().findById(savedAudit.getId(), AuditLog.class)).isNull();
        assertThat(
                mongo().findOne(Query.query(Criteria.where("code").is(upsertCode)), Faculty.class))
            .isNull();
        assertThat(mongo().findOne(Query.query(Criteria.where("code").is(famCode)), Faculty.class))
            .isNull();

        // Bản ghi có sẵn từ trước vẫn còn nguyên vẹn kèm giá trị đã update
        Term remaining = mongo().findById(preExistingTermId.toHexString(), Term.class);
        assertThat(remaining).isNotNull();
        assertThat(remaining.getCode()).isEqualTo(preExistingTermCode);
        assertThat(remaining.getAcademicYear()).isEqualTo("2025-2026-UPDATED");
      } finally {
        externalDb.getCollection("terms").deleteOne(Filters.eq("_id", preExistingTermId));
      }
    }
  }
}
