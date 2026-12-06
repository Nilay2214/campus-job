package com.placement.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * Configures bounded asynchronous execution for non-critical outbound emails.
 * Critical security/auth flows (such as password reset) intentionally execute synchronously
 * so delivery failures are never masked by background execution.
 */
@Configuration
@EnableAsync
public class AsyncMailConfig implements AsyncConfigurer {

    private static final Logger log = LoggerFactory.getLogger(AsyncMailConfig.class);

    @Value("${app.mail.async.core-pool-size:2}")
    private int corePoolSize;

    @Value("${app.mail.async.max-pool-size:5}")
    private int maxPoolSize;

    @Value("${app.mail.async.queue-capacity:100}")
    private int queueCapacity;

    @Bean(name = "mailTaskExecutor")
    public ThreadPoolTaskExecutor mailTaskExecutor() {
        int safeCore = Math.max(1, corePoolSize);
        int safeMax = Math.max(safeCore, maxPoolSize);
        int safeQueue = Math.max(10, queueCapacity);

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(safeCore);
        executor.setMaxPoolSize(safeMax);
        executor.setQueueCapacity(safeQueue);
        executor.setThreadNamePrefix("campusjobs-mail-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(15);
        executor.setRejectedExecutionHandler((task, pool) -> {
            log.error("Mail executor queue saturated (core={}, max={}, queue={}); rejecting background email task.",
                    safeCore, safeMax, safeQueue);
            throw new RejectedExecutionException("Email executor queue capacity exceeded");
        });
        executor.initialize();
        return executor;
    }

    @Override
    public Executor getAsyncExecutor() {
        return mailTaskExecutor();
    }

    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        // Log only method name and exception type/message — never dump method arguments (which may contain links/tokens).
        return (ex, method, params) -> log.error(
                "Uncaught exception in async email method '{}': {} ({})",
                method.getName(),
                ex.getClass().getSimpleName(),
                ex.getMessage()
        );
    }
}
