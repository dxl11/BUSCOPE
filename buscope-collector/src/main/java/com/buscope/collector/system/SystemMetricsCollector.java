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

@Component
@Slf4j
public class SystemMetricsCollector {

    @Autowired
    private SystemMetricRepository systemMetricRepository;

    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    private final MemoryMXBean memoryBean = ManagementFactory.getMemoryMXBean();
    private final ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
    private final com.sun.management.OperatingSystemMXBean osBean = 
            (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

    public void startCollecting(Long executionId, int intervalSeconds) {
        scheduler.scheduleAtFixedRate(() -> {
            try {
                collectAndSave(executionId);
            } catch (Exception e) {
                log.error("Failed to collect system metrics", e);
            }
        }, 0, intervalSeconds, TimeUnit.SECONDS);
    }

    public void stopCollecting() {
        scheduler.shutdown();
    }

    private void collectAndSave(Long executionId) {
        SystemMetric metric = new SystemMetric();
        metric.setExecutionId(executionId);
        metric.setMetricTime(LocalDateTime.now());

        // CPU usage
        double cpuUsage = osBean.getProcessCpuLoad() * 100;
        metric.setCpuUsage(BigDecimal.valueOf(cpuUsage));

        // Memory usage
        long usedMemory = memoryBean.getHeapMemoryUsage().getUsed();
        metric.setMemoryUsedMb(usedMemory / (1024 * 1024));

        // GC info
        long gcCount = 0;
        long gcTime = 0;
        for (java.lang.management.GarbageCollectorMXBean gcBean : 
                ManagementFactory.getGarbageCollectorMXBeans()) {
            gcCount += gcBean.getCollectionCount();
            gcTime += gcBean.getCollectionTime();
        }
        metric.setGcCount((int) gcCount);
        metric.setGcTimeMs((int) gcTime);

        // Thread count
        metric.setThreadCount(threadBean.getThreadCount());

        // Connection pool (would need to be injected from HikariCP)
        // For now, set to null
        metric.setConnectionPoolActive(null);
        metric.setConnectionPoolIdle(null);

        systemMetricRepository.save(metric);
    }
}
