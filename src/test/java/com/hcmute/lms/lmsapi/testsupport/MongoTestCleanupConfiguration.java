package com.hcmute.lms.lmsapi.testsupport;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.mongodb.autoconfigure.MongoClientSettingsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;

/**
 * Cấu hình gắn {@link MongoTestInsertTracker} vào MongoClient trong các bài test tích hợp và dọn
 * dẹp bản ghi sinh lúc khởi tạo {@code ApplicationContext} khi đóng context.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(MongoClientSettingsBuilderCustomizer.class)
public class MongoTestCleanupConfiguration {

  @Bean
  MongoTestInsertTracker mongoTestInsertTracker() {
    return new MongoTestInsertTracker();
  }

  @Bean
  MongoClientSettingsBuilderCustomizer mongoTestInsertTrackerCustomizer(
      MongoTestInsertTracker tracker) {
    return builder -> builder.addCommandListener(tracker);
  }

  @Bean
  DisposableBean mongoTestContextCleanupHook(
      MongoDatabaseFactory mongoDatabaseFactory, MongoTestInsertTracker tracker) {
    return () -> tracker.cleanupContextScope(mongoDatabaseFactory.getMongoDatabase());
  }
}
