package com.buscope.collector.system;

import com.buscope.storage.model.SystemMetric;
import com.buscope.storage.repository.SystemMetricRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.ThreadMXBean;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 系统指标采集器
 * 
 * <p>通过 JMX（Java Management Extensions）采集系统级性能指标：
 * <ul>
 *   <li>CPU 使用率：进程 CPU 使用率</li>
 *   <li>内存使用量：堆内存使用量</li>
 *   <li>GC 信息：GC 次数和耗时</li>
 *   <li>线程数：当前线程数量</li>
 *   <li>连接池状态：数据库连接池使用情况（需要额外配置）</li>
 * </ul>
 * 支持定时采集，默认每 5 秒采集一次。</p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class SystemMetricsCollector {

    @Autowired
    private SystemMetricRepository systemMetricRepository;

    /** 定时任务调度器，用于定期采集系统指标 */
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    /** 内存管理 Bean，用于获取内存使用情况 */
    private final MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
    /** 线程管理 Bean，用于获取线程信息 */
    private final ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
    /** 操作系统 Bean，用于获取 CPU 使用率 */
    private final com.sun.management.OperatingSystemMXBean osBean = 
            (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

    /**
     * 开始采集系统指标
     * 
     * <p>启动定时任务，按指定间隔采集系统指标并保存到数据库</p>
     * 
     * @param executionId 执行 ID
     * @param intervalSeconds 采集间隔（秒）
     */
    public void startCollecting(Long executionId, int intervalSeconds) {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                collectAndSave(executionId);
            } catch (Exception e) {
                log.error("Failed to collect system metrics", e);
            }
        }, 0, intervalSeconds, TimeUnit.SECONDS);
    }

    /**
     * 停止采集系统指标
     * 
     * <p>关闭定时任务调度器</p>
     */
    public void stopCollecting() {
        scheduler.shutdown();
    }

    /**
     * 采集并保存系统指标
     * 
     * <p>通过 JMX 采集当前时刻的系统指标并保存到数据库</p>
     * 
     * @param executionId 执行 ID
     */
    private void collectAndSave(Long executionId) {
        SystemMetric metric = new SystemMetric();
        metric.setExecutionId(executionId);
        metric.setMetricTime(LocalDateTime.now());

        // CPU 使用率：进程 CPU 使用率（0-100%）
        double cpuUsage = osBean.getProcessCpuLoad() * 100;
        metric.setCpuUsage(BigDecimal.valueOf(cpuUsage));

        // 内存使用量：堆内存已使用量（MB）
        long usedMemory = memoryBean.getHeapMemoryUsage().getUsed();
        metric.setMemoryUsedMb(usedMemory / (1024 * 1024));

        // GC 信息：累计 GC 次数和耗时
        long gcCount = 0;
        long gcTime = 0;
        for (java.lang.management.GarbageCollectorMXBean gcBean : 
                ManagementFactory.getGarbageCollectorMXBeans()) {
            gcCount += gcBean.getCollectionCount();
            gcTime += gcBean.getCollectionTime();
        }
        metric.setGcCount((int) gcCount);
        metric.setGcTimeMs((int) gcTime);

        // 线程数：当前活跃线程数
        metric.setThreadCount(threadBean.getThreadCount());

        // 连接池状态：需要从 HikariCP 注入，当前未实现
        metric.setConnectionPoolActive(null);
        metric.setConnectionPoolIdle(null);

        systemMetricRepository.save(metric);
    }
}
