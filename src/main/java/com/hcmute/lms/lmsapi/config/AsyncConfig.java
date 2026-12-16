package com.hcmute.lms.lmsapi.config;

import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** Cấu hình thread pool cho tác vụ đo lường bất đồng bộ và lịch quét lượt tính bị treo (F06). */
@Configuration
public class AsyncConfig {

  @Bean(name = "calculationTaskExecutor")
  public Executor calculationTaskExecutor(
      @Value("${app.calculation.executor.core-pool-size:2}") int corePoolSize,
      @Value("${app.calculation.executor.max-pool-size:4}") int maxPoolSize,
      @Value("${app.calculation.executor.queue-capacity:32}") int queueCapacity) {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(Math.max(1, corePoolSize));
    executor.setMaxPoolSize(Math.max(Math.max(1, corePoolSize), maxPoolSize));
    executor.setQueueCapacity(Math.max(1, queueCapacity));
    executor.setThreadNamePrefix("calc-worker-");
    executor.setWaitForTasksToCompleteOnShutdown(true);
    executor.setAwaitTerminationSeconds(30);
    executor.initialize();
    return executor;
  }

  @Configuration
  @EnableScheduling
  @ConditionalOnProperty(
      name = "app.calculation.scheduling-enabled",
      havingValue = "true",
      matchIfMissing = true)
  static class CalculationSchedulingConfig {}
}
