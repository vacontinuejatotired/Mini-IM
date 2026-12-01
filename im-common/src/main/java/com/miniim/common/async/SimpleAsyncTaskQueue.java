package com.miniim.common.async;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 基于单线程池的简易异步任务队列（默认实现）。
 *
 * <p>使用独立守护线程处理，适合 READ 回执等低吞吐异步任务。
 * 如需替换为 RocketMQ 等消息队列，自行实现 {@link AsyncTaskQueue} 并标注 {@code @Primary} 即可。</p>
 */
@Slf4j
@Component
public class SimpleAsyncTaskQueue implements AsyncTaskQueue {

    private ExecutorService executor;

    @PostConstruct
    public void init() {
        executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "async-task-queue");
            t.setDaemon(true);
            return t;
        });
        log.info("SimpleAsyncTaskQueue initialized");
    }

    @PreDestroy
    public void destroy() {
        if (executor != null) {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(3, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public void publish(String topic, Runnable task) {
        executor.submit(() -> {
            try {
                task.run();
            } catch (Exception e) {
                log.error("Async task failed: topic={}", topic, e);
            }
        });
    }
}