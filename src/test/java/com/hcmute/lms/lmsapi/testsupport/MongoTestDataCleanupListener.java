package com.hcmute.lms.lmsapi.testsupport;

import org.springframework.core.Ordered;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;

/**
 * Tự động đánh dấu phạm vi trước mỗi test method và dọn sạch các bản ghi MongoDB vừa được thêm mới
 * ngay sau khi test method kết thúc (kể cả khi test thất bại).
 */
public class MongoTestDataCleanupListener extends AbstractTestExecutionListener {

  @Override
  public int getOrder() {
    return Ordered.LOWEST_PRECEDENCE;
  }

  @Override
  public void beforeTestMethod(TestContext testContext) {
    testContext
        .getApplicationContext()
        .getBeansOfType(MongoTestInsertTracker.class)
        .values()
        .stream()
        .findFirst()
        .ifPresent(MongoTestInsertTracker::beginMethodScope);
  }

  @Override
  public void afterTestMethod(TestContext testContext) {
    if (!testContext.hasApplicationContext()) {
      return;
    }
    var context = testContext.getApplicationContext();
    var tracker =
        context.getBeansOfType(MongoTestInsertTracker.class).values().stream().findFirst();
    var factory = context.getBeansOfType(MongoDatabaseFactory.class).values().stream().findFirst();
    if (tracker.isPresent() && factory.isPresent()) {
      tracker.get().cleanupMethodScope(factory.get().getMongoDatabase());
    }
  }
}
