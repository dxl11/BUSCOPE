package com.buscope.engine.generator;

import com.buscope.dsl.model.ExecutionPlan;
import com.buscope.engine.executor.ScenarioExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 负载生成器
 * 
 * <p>负责生成和管理压测负载：
 * <ul>
 *   <li>控制并发用户数</li>
 *   <li>实现爬坡（ramp-up）策略</li>
 *   <li>管理压测持续时间</li>
 *   <li>协调多个并发用户会话的执行</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class LoadGenerator {

    @Autowired
    private ScenarioExecutor scenarioExecutor;

    /** 定时任务调度器，用于控制爬坡过程 */
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    /** 活跃的执行记录映射：执行 ID -> 负载执行对象 */
    private final Map<Long, LoadExecution> activeExecutions = new ConcurrentHashMap<>();

    /**
     * 启动负载测试
     * 
     * <p>创建负载执行记录并异步启动压测</p>
     * 
     * @param plan 执行计划
     * @param executionId 执行 ID
     * @return 负载执行对象
     */
    public LoadExecution startLoadTest(ExecutionPlan plan, Long executionId) {
        LoadExecution loadExecution = new LoadExecution();
        loadExecution.setExecutionId(executionId);
        loadExecution.setPlan(plan);
        loadExecution.setStartTime(LocalDateTime.now());
        loadExecution.setStatus(LoadExecution.Status.RUNNING);

        activeExecutions.put(executionId, loadExecution);

        // 解析配置：持续时间、爬坡时间、并发数
        Duration duration = parseDuration(plan.getConfig().getDuration());
        Duration rampUp = parseDuration(plan.getConfig().getRampUp());
        int concurrency = plan.getConfig().getConcurrency();

        // 异步执行负载测试
        CompletableFuture.runAsync(() -> {
            try {
                executeLoadTest(loadExecution, concurrency, rampUp, duration);
            } catch (Exception e) {
                log.error("Load test execution failed", e);
                loadExecution.setStatus(LoadExecution.Status.FAILED);
                loadExecution.setErrorMessage(e.getMessage());
            }
        });

        return loadExecution;
    }

    /**
     * 执行负载测试
     * 
     * <p>实现爬坡策略和并发控制：
     * <ol>
     *   <li>爬坡阶段：逐步增加并发用户数</li>
     *   <li>稳定阶段：维持目标并发数执行场景</li>
     *   <li>每个用户会话循环执行场景直到时间结束</li>
     * </ol></p>
     * 
     * @param loadExecution 负载执行对象
     * @param targetConcurrency 目标并发用户数
     * @param rampUp 爬坡时间
     * @param duration 压测持续时间
     */
    private void executeLoadTest(LoadExecution loadExecution, int targetConcurrency, 
                                 Duration rampUp, Duration duration) {
        ExecutorService executor = Executors.newFixedThreadPool(targetConcurrency);
        AtomicInteger activeThreads = new AtomicInteger(0); // 当前活跃线程数
        CountDownLatch completionLatch = new CountDownLatch(targetConcurrency);

        LocalDateTime endTime = loadExecution.getStartTime().plus(duration);
        LocalDateTime rampUpEndTime = loadExecution.getStartTime().plus(rampUp);

        // 爬坡阶段：计算每秒需要启动的线程数
        int threadsPerSecond = targetConcurrency / (int) rampUp.getSeconds();
        if (threadsPerSecond == 0) threadsPerSecond = 1; // 至少每秒启动 1 个线程

        // 定时任务：每秒启动一定数量的线程，直到达到目标并发数
        ScheduledFuture<?> rampUpTask = scheduler.scheduleAtFixedRate(() -> {
            if (LocalDateTime.now().isBefore(rampUpEndTime) && 
                activeThreads.get() < targetConcurrency) {
                int threadsToAdd = Math.min(threadsPerSecond, 
                        targetConcurrency - activeThreads.get());
                for (int i = 0; i < threadsToAdd; i++) {
                    executor.submit(() -> {
                        activeThreads.incrementAndGet();
                        try {
                            runUserSession(loadExecution, endTime);
                        } finally {
                            activeThreads.decrementAndGet();
                            completionLatch.countDown();
                        }
                    });
                }
            }
        }, 0, 1, TimeUnit.SECONDS);

        // 等待所有线程完成
        try {
            completionLatch.await(duration.getSeconds() + rampUp.getSeconds() + 60, TimeUnit.SECONDS);
            rampUpTask.cancel(false); // 取消爬坡任务
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            // 关闭线程池
            executor.shutdown();
            try {
                executor.awaitTermination(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                executor.shutdownNow(); // 强制关闭
            }
        }

        loadExecution.setEndTime(LocalDateTime.now());
        loadExecution.setStatus(LoadExecution.Status.COMPLETED);
    }

    /**
     * 运行用户会话
     * 
     * <p>模拟一个用户的行为：循环执行场景，直到压测时间结束。
     * 每次执行后会有思考时间（think time），模拟真实用户的操作间隔。</p>
     * 
     * @param loadExecution 负载执行对象
     * @param endTime 压测结束时间
     */
    private void runUserSession(LoadExecution loadExecution, LocalDateTime endTime) {
        while (LocalDateTime.now().isBefore(endTime)) {
            // 生成唯一请求 ID
            String requestId = UUID.randomUUID().toString();
            // 执行场景
            ScenarioExecutor.ExecutionResult result = scenarioExecutor.execute(
                    loadExecution.getPlan(), requestId);
            
            loadExecution.addResult(result);

            // 思考时间：模拟用户操作间隔（如 "1-3s" 表示随机等待 1-3 秒）
            Duration thinkTime = parseDuration(loadExecution.getPlan().getConfig().getThinkTime());
            if (thinkTime.toMillis() > 0) {
                try {
                    Thread.sleep(thinkTime.toMillis());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    /**
     * 解析持续时间字符串
     * 
     * <p>支持多种格式：
     * <ul>
     *   <li>"30s" - 30 秒</li>
     *   <li>"5m" - 5 分钟</li>
     *   <li>"1h" - 1 小时</li>
     *   <li>纯数字 - 视为秒数</li>
     * </ul></p>
     * 
     * @param durationStr 持续时间字符串
     * @return Duration 对象
     */
    private Duration parseDuration(String durationStr) {
        if (durationStr == null || durationStr.isEmpty()) {
            return Duration.ZERO;
        }

        durationStr = durationStr.trim().toLowerCase();
        if (durationStr.endsWith("s")) {
            return Duration.ofSeconds(Long.parseLong(durationStr.substring(0, durationStr.length() - 1)));
        } else if (durationStr.endsWith("m")) {
            return Duration.ofMinutes(Long.parseLong(durationStr.substring(0, durationStr.length() - 1)));
        } else if (durationStr.endsWith("h")) {
            return Duration.ofHours(Long.parseLong(durationStr.substring(0, durationStr.length() - 1)));
        } else {
            // 尝试解析为秒数
            return Duration.ofSeconds(Long.parseLong(durationStr));
        }
    }

    /**
     * 获取负载执行对象
     * 
     * @param executionId 执行 ID
     * @return 负载执行对象，如果不存在返回 null
     */
    public LoadExecution getLoadExecution(Long executionId) {
        return activeExecutions.get(executionId);
    }

    /**
     * 停止负载测试
     * 
     * <p>将执行状态设置为 CANCELLED，停止压测</p>
     * 
     * @param executionId 执行 ID
     */
    public void stopLoadTest(Long executionId) {
        LoadExecution loadExecution = activeExecutions.get(executionId);
        if (loadExecution != null) {
            loadExecution.setStatus(LoadExecution.Status.CANCELLED);
        }
    }

    /**
     * 负载执行对象
     * 
     * <p>包含负载测试的执行状态和结果</p>
     */
    public static class LoadExecution {
        /** 执行 ID */
        private Long executionId;
        /** 执行计划 */
        private ExecutionPlan plan;
        /** 开始时间 */
        private LocalDateTime startTime;
        /** 结束时间 */
        private LocalDateTime endTime;
        /** 执行状态 */
        private Status status;
        /** 错误消息 */
        private String errorMessage;
        /** 执行结果列表（线程安全） */
        private List<ScenarioExecutor.ExecutionResult> results = new CopyOnWriteArrayList<>();

        /**
         * 添加执行结果
         * 
         * @param result 场景执行结果
         */
        public void addResult(ScenarioExecutor.ExecutionResult result) {
            results.add(result);
        }

        // Getters and setters
        public Long getExecutionId() { return executionId; }
        public void setExecutionId(Long executionId) { this.executionId = executionId; }
        
        public ExecutionPlan getPlan() { return plan; }
        public void setPlan(ExecutionPlan plan) { this.plan = plan; }
        
        public LocalDateTime getStartTime() { return startTime; }
        public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
        
        public LocalDateTime getEndTime() { return endTime; }
        public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }
        
        public Status getStatus() { return status; }
        public void setStatus(Status status) { this.status = status; }
        
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
        
        public List<ScenarioExecutor.ExecutionResult> getResults() { return results; }
        public void setResults(List<ScenarioExecutor.ExecutionResult> results) { this.results = results; }

        /**
         * 执行状态枚举
         */
        public enum Status {
            /** 运行中 */
            RUNNING, 
            /** 已完成 */
            COMPLETED, 
            /** 执行失败 */
            FAILED, 
            /** 已取消 */
            CANCELLED
        }
    }
}
