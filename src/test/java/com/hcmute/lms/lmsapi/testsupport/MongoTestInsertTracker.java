package com.hcmute.lms.lmsapi.testsupport;

import com.mongodb.client.MongoDatabase;
import com.mongodb.event.CommandFailedEvent;
import com.mongodb.event.CommandListener;
import com.mongodb.event.CommandStartedEvent;
import com.mongodb.event.CommandSucceededEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.bson.BsonArray;
import org.bson.BsonDocument;
import org.bson.BsonValue;

/**
 * Theo dõi chính xác các document được tạo mới ở tầng MongoDB Driver ({@link CommandListener}) để
 * dọn sạch dữ liệu sinh ra trong test mà tuyệt đối không chạm vào dữ liệu có sẵn trong CSDL.
 */
@Slf4j
public class MongoTestInsertTracker implements CommandListener {

  private static final Set<String> SYSTEM_DATABASES = Set.of("admin", "local", "config");
  private static final int DELETE_BATCH_SIZE = 1000;

  private final ConcurrentMap<Integer, PendingInsert> pendingInserts = new ConcurrentHashMap<>();
  private final ConcurrentMap<Integer, CollectionTarget> pendingUpsertTargets =
      new ConcurrentHashMap<>();
  private final ConcurrentMap<CollectionTarget, Set<BsonValue>> contextInserted =
      new ConcurrentHashMap<>();
  private final ConcurrentMap<CollectionTarget, Set<BsonValue>> methodInserted =
      new ConcurrentHashMap<>();
  private final AtomicBoolean methodScopeActive = new AtomicBoolean(false);

  private record CollectionTarget(String database, String collection) {}

  private record PendingInsert(CollectionTarget target, List<BsonValue> ids) {}

  @Override
  public void commandStarted(CommandStartedEvent event) {
    try {
      String database = event.getDatabaseName();
      if (database == null || SYSTEM_DATABASES.contains(database)) {
        return;
      }
      String cmdName = event.getCommandName();
      BsonDocument cmd = event.getCommand();
      if ("insert".equals(cmdName)) {
        BsonValue collVal = cmd.get("insert");
        if (collVal == null || !collVal.isString()) {
          return;
        }
        String collection = collVal.asString().getValue();
        BsonArray docs = cmd.getArray("documents", null);
        if (docs == null || docs.isEmpty()) {
          return;
        }
        List<BsonValue> ids = new ArrayList<>(docs.size());
        for (BsonValue docVal : docs) {
          if (docVal != null && docVal.isDocument()) {
            ids.add(cloneIfDocument(docVal.asDocument().get("_id")));
          } else {
            ids.add(null);
          }
        }
        pendingInserts.put(
            event.getRequestId(),
            new PendingInsert(
                new CollectionTarget(database, collection), Collections.unmodifiableList(ids)));
      } else if ("update".equals(cmdName) || "findAndModify".equals(cmdName)) {
        BsonValue collVal = cmd.get(cmdName);
        if (collVal != null && collVal.isString()) {
          pendingUpsertTargets.put(
              event.getRequestId(), new CollectionTarget(database, collVal.asString().getValue()));
        }
      }
    } catch (RuntimeException ex) {
      log.debug("Lỗi không mong muốn khi theo dõi commandStarted MongoDB test", ex);
    }
  }

  @Override
  public void commandSucceeded(CommandSucceededEvent event) {
    try {
      String cmdName = event.getCommandName();
      if ("insert".equals(cmdName)) {
        PendingInsert pending = pendingInserts.remove(event.getRequestId());
        if (pending == null) {
          return;
        }
        Set<Integer> failedIndexes = extractFailedIndexes(event.getResponse());
        List<BsonValue> ids = pending.ids();
        for (int i = 0; i < ids.size(); i++) {
          BsonValue id = ids.get(i);
          if (!failedIndexes.contains(i) && id != null && !id.isNull()) {
            recordInserted(pending.target(), id);
          }
        }
      } else if ("update".equals(cmdName)) {
        CollectionTarget target = pendingUpsertTargets.remove(event.getRequestId());
        BsonDocument response = event.getResponse();
        if (target == null || response == null) {
          return;
        }
        BsonArray upserted = response.getArray("upserted", null);
        if (upserted != null) {
          for (BsonValue item : upserted) {
            if (item != null && item.isDocument()) {
              BsonValue id = item.asDocument().get("_id");
              if (id != null && !id.isNull()) {
                recordInserted(target, id);
              }
            }
          }
        }
      } else if ("findAndModify".equals(cmdName)) {
        CollectionTarget target = pendingUpsertTargets.remove(event.getRequestId());
        BsonDocument response = event.getResponse();
        if (target == null || response == null) {
          return;
        }
        BsonDocument leo = response.getDocument("lastErrorObject", null);
        if (leo != null && leo.containsKey("upserted")) {
          BsonValue id = leo.get("upserted");
          if (id != null && !id.isNull()) {
            recordInserted(target, id);
          }
        }
      }
    } catch (RuntimeException ex) {
      log.debug("Lỗi không mong muốn khi theo dõi commandSucceeded MongoDB test", ex);
    }
  }

  @Override
  public void commandFailed(CommandFailedEvent event) {
    pendingInserts.remove(event.getRequestId());
    pendingUpsertTargets.remove(event.getRequestId());
  }

  /** Bắt đầu phạm vi theo dõi cho một test method. */
  public void beginMethodScope() {
    methodInserted.clear();
    methodScopeActive.set(true);
  }

  /** Kết thúc phạm vi test method và xóa toàn bộ bản ghi tạo mới trong method đó. */
  public void cleanupMethodScope(MongoDatabase database) {
    methodScopeActive.set(false);
    cleanupMap(methodInserted, database);
  }

  /** Xóa toàn bộ bản ghi tạo mới trong giai đoạn khởi tạo context. */
  public void cleanupContextScope(MongoDatabase database) {
    cleanupMap(contextInserted, database);
  }

  private void recordInserted(CollectionTarget target, BsonValue id) {
    ConcurrentMap<CollectionTarget, Set<BsonValue>> targetMap =
        methodScopeActive.get() ? methodInserted : contextInserted;
    targetMap
        .computeIfAbsent(target, ignored -> ConcurrentHashMap.newKeySet())
        .add(cloneIfDocument(id));
  }

  private static Set<Integer> extractFailedIndexes(BsonDocument response) {
    if (response == null) {
      return Set.of();
    }
    BsonArray writeErrors = response.getArray("writeErrors", null);
    if (writeErrors == null || writeErrors.isEmpty()) {
      return Set.of();
    }
    Set<Integer> failed = new HashSet<>();
    for (BsonValue err : writeErrors) {
      if (err != null && err.isDocument()) {
        BsonValue idx = err.asDocument().get("index");
        if (idx != null && idx.isInt32()) {
          failed.add(idx.asInt32().getValue());
        }
      }
    }
    return failed;
  }

  private static BsonValue cloneIfDocument(BsonValue value) {
    return (value != null && value.isDocument()) ? value.asDocument().clone() : value;
  }

  private void cleanupMap(
      ConcurrentMap<CollectionTarget, Set<BsonValue>> source, MongoDatabase database) {
    if (database == null) {
      return;
    }
    String dbName = database.getName();
    List<CollectionTarget> targets =
        source.keySet().stream().filter(t -> dbName.equals(t.database())).toList();
    for (CollectionTarget target : targets) {
      Set<BsonValue> ids = source.remove(target);
      if (ids == null || ids.isEmpty()) {
        continue;
      }
      List<BsonValue> batch = new ArrayList<>(DELETE_BATCH_SIZE);
      for (BsonValue id : ids) {
        batch.add(id);
        if (batch.size() >= DELETE_BATCH_SIZE) {
          deleteBatch(database, target.collection(), batch);
          batch.clear();
        }
      }
      if (!batch.isEmpty()) {
        deleteBatch(database, target.collection(), batch);
      }
    }
  }

  private static void deleteBatch(
      MongoDatabase database, String collection, List<BsonValue> batch) {
    database
        .getCollection(collection)
        .deleteMany(new BsonDocument("_id", new BsonDocument("$in", new BsonArray(batch))));
  }
}
