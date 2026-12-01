package com.miniim.common.async;

/**
 * 异步任务队列 — 轻量消息队列抽象。
 *
 * <p>当前使用 {@link SimpleAsyncTaskQueue 内存队列} 异步处理，
 * 可替换为 RocketMQ / RabbitMQ 等实现。</p>
 *
 * <p>替换方式：实现本接口并标注 {@code @Primary}，
 * Spring Boot 会自动替换默认的内存实现。</p>
 */
public interface AsyncTaskQueue {

    /**
     * 发布一个异步任务。
     *
     * @param topic  任务主题（如 "read_receipt"），用于分类/路由
     * @param task   可执行任务
     */
    void publish(String topic, Runnable task);
}