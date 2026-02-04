package com.buscope.analyzer.bottleneck;

import com.buscope.storage.model.*;
import com.buscope.storage.repository.*;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 瓶颈检测器
 * 
 * <p>分析压测指标数据，识别性能瓶颈：
 * <ul>
 *   <li>慢 SQL 检测：基于 P95/P99 分位数识别执行缓慢的 SQL</li>
 *   <li>锁竞争检测：识别数据库锁等待问题</li>
 *   <li>资源瓶颈检测：识别 CPU、内存等系统资源瓶颈</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class BottleneckDetector {

    @Autowired
    private SqlMetricRepository sqlMetricRepository;
    
    @Autowired
    private ApiMetricRepository apiMetricRepository;
    
    @Autowired
    private SystemMetricRepository systemMetricRepository;
    
    @Autowired
    private MetricCorrelationRepository correlationRepository;

    /**
     * 检测所有类型的瓶颈
     * 
     * @param executionId 执行 ID
     * @return 检测到的瓶颈列表
     */
    public List<Bottleneck> detectBottlenecks(Long executionId) {
        List<Bottleneck> bottlenecks = new ArrayList<>();
        
        // 检测慢 SQL
        bottlenecks.addAll(detectSlowSqls(executionId));
        // 检测锁竞争
        bottlenecks.addAll(detectLockContention(executionId));
        // 检测资源瓶颈
        bottlenecks.addAll(detectResourceBottlenecks(executionId));
        
        return bottlenecks;
    }

    /**
     * 检测慢 SQL
     * 
     * <p>按 SQL 哈希分组，计算每个 SQL 的分位数（P50/P95/P99），
     * 如果 P95 > 100ms 或 P99 > 500ms，则识别为慢 SQL</p>
     * 
     * @param executionId 执行 ID
     * @return 检测到的慢 SQL 瓶颈列表
     */
    private List<Bottleneck> detectSlowSqls(Long executionId) {
        List<Bottleneck> bottlenecks = new ArrayList<>();
        
        // 查找慢 SQL：P95 > 100ms 或 P99 > 500ms
        List<SqlMetric> sqlMetrics = sqlMetricRepository.findByExecutionId(executionId);
        
        // 按 SQL 哈希分组（相同 SQL 模板的不同参数执行归为一组）
        Map<String, List<SqlMetric>> sqlGroups = sqlMetrics.stream()
                .filter(m -> m.getSqlHash() != null)
                .collect(Collectors.groupingBy(SqlMetric::getSqlHash));

        for (Map.Entry<String, List<SqlMetric>> entry : sqlGroups.entrySet()) {
            List<SqlMetric> metrics = entry.getValue();
            if (metrics.isEmpty()) {
                continue;
            }

            // 提取所有执行耗时并排序
            List<Integer> durations = metrics.stream()
                    .map(SqlMetric::getDurationMs)
                    .filter(Objects::nonNull)
                    .sorted()
                    .collect(Collectors.toList());

            if (durations.isEmpty()) {
                continue;
            }

            // 计算分位数：P50（中位数）、P95、P99
            int p50 = durations.get(durations.size() / 2);
            int p95 = durations.get((int) (durations.size() * 0.95));
            int p99 = durations.get(Math.min((int) (durations.size() * 0.99), durations.size() - 1));

            // 判断是否为慢 SQL
            if (p95 > 100 || p99 > 500) {
                Bottleneck bottleneck = new Bottleneck();
                bottleneck.setType(BottleneckType.SQL_SLOW);
                bottleneck.setSeverity(p99 > 500 ? Severity.HIGH : Severity.MEDIUM);
                bottleneck.setDescription(String.format(
                        "SQL执行缓慢: P95=%dms, P99=%dms", p95, p99));
                
                BottleneckEvidence evidence = new BottleneckEvidence();
                evidence.setSqlHash(entry.getKey());
                evidence.setSqlTemplate(metrics.get(0).getSqlTemplate());
                evidence.setP50(p50);
                evidence.setP95(p95);
                evidence.setP99(p99);
                evidence.setAffectedRequests(metrics.size());
                bottleneck.setEvidence(evidence);

                // 推断根本原因：根据延迟特征和并发量推断可能的原因
                if (p99 > 500 && metrics.size() > 100) {
                    // P99 > 500ms 且执行次数多：高并发下的索引竞争或表锁
                    bottleneck.setRootCause("高并发下索引竞争或表锁等待");
                } else if (p95 > 200) {
                    // P95 > 200ms：执行计划不佳或缺少索引
                    bottleneck.setRootCause("SQL执行计划不佳或缺少索引");
                } else {
                    // 其他情况：一般性优化建议
                    bottleneck.setRootCause("SQL执行时间较长，需要优化");
                }

                bottlenecks.add(bottleneck);
            }
        }

        return bottlenecks;
    }

    /**
     * 检测锁竞争瓶颈
     * 
     * <p>统计所有 SQL 的锁等待时间，计算 P95/P99。
     * 如果 P95 > 20ms 或 P99 > 50ms，识别为锁竞争瓶颈。</p>
     * 
     * @param executionId 执行 ID
     * @return 检测到的锁竞争瓶颈列表
     */
    private List<Bottleneck> detectLockContention(Long executionId) {
        List<Bottleneck> bottlenecks = new ArrayList<>();
        
        List<SqlMetric> sqlMetrics = sqlMetricRepository.findByExecutionId(executionId);
        
        // 提取所有锁等待时间（> 0）并排序
        List<Integer> lockWaits = sqlMetrics.stream()
                .map(SqlMetric::getLockWaitMs)
                .filter(Objects::nonNull)
                .filter(wait -> wait > 0) // 只统计有锁等待的记录
                .sorted()
                .collect(Collectors.toList());

        if (lockWaits.isEmpty()) {
            return bottlenecks;
        }

        // 计算锁等待时间的分位数
        int p95 = lockWaits.get((int) (lockWaits.size() * 0.95));
        int p99 = lockWaits.get(Math.min((int) (lockWaits.size() * 0.99), lockWaits.size() - 1));

        // 判断是否存在锁竞争：P95 > 20ms 或 P99 > 50ms
        if (p95 > 20 || p99 > 50) {
            Bottleneck bottleneck = new Bottleneck();
            bottleneck.setType(BottleneckType.LOCK_CONTENTION);
            bottleneck.setSeverity(p99 > 100 ? Severity.HIGH : Severity.MEDIUM);
            bottleneck.setDescription(String.format(
                    "数据库锁竞争: P95=%dms, P99=%dms", p95, p99));
            
            BottleneckEvidence evidence = new BottleneckEvidence();
            evidence.setLockWaitP95(p95);
            evidence.setLockWaitP99(p99);
            evidence.setAffectedRequests(lockWaits.size());
            bottleneck.setEvidence(evidence);
            bottleneck.setRootCause("热点数据行锁竞争或表锁等待");
            
            bottlenecks.add(bottleneck);
        }

        return bottlenecks;
    }

    /**
     * 检测资源瓶颈
     * 
     * <p>分析系统资源使用情况，识别 CPU 和内存瓶颈：
     * <ul>
     *   <li>CPU 瓶颈：平均 CPU 使用率 > 80%</li>
     *   <li>内存瓶颈：平均内存使用量 > 8GB</li>
     * </ul></p>
     * 
     * @param executionId 执行 ID
     * @return 检测到的资源瓶颈列表
     */
    private List<Bottleneck> detectResourceBottlenecks(Long executionId) {
        List<Bottleneck> bottlenecks = new ArrayList<>();
        
        List<SystemMetric> systemMetrics = systemMetricRepository.findByExecutionId(executionId);
        
        if (systemMetrics.isEmpty()) {
            return bottlenecks;
        }

        // CPU 瓶颈检测：计算平均 CPU 使用率
        OptionalDouble avgCpu = systemMetrics.stream()
                .map(SystemMetric::getCpuUsage)
                .filter(Objects::nonNull)
                .mapToDouble(cpu -> cpu.doubleValue())
                .average();

        if (avgCpu.isPresent() && avgCpu.getAsDouble() > 80) {
            Bottleneck bottleneck = new Bottleneck();
            bottleneck.setType(BottleneckType.CPU_HIGH);
            bottleneck.setSeverity(Severity.HIGH);
            bottleneck.setDescription(String.format("CPU使用率过高: %.2f%%", avgCpu.getAsDouble()));
            bottleneck.setRootCause("CPU资源不足，需要扩容或优化计算密集型操作");
            bottlenecks.add(bottleneck);
        }

        // 内存瓶颈检测：计算平均内存使用量
        OptionalDouble avgMemory = systemMetrics.stream()
                .map(SystemMetric::getMemoryUsedMb)
                .filter(Objects::nonNull)
                .mapToLong(m -> m)
                .average();

        if (avgMemory.isPresent() && avgMemory.getAsDouble() > 8 * 1024) { // 8GB 阈值
            Bottleneck bottleneck = new Bottleneck();
            bottleneck.setType(BottleneckType.MEMORY_HIGH);
            bottleneck.setSeverity(Severity.MEDIUM);
            bottleneck.setDescription(String.format("内存使用过高: %.2fMB", avgMemory.getAsDouble()));
            bottleneck.setRootCause("内存使用接近上限，可能导致GC频繁");
            bottlenecks.add(bottleneck);
        }

        return bottlenecks;
    }

    @Data
    public static class Bottleneck {
        private BottleneckType type;
        private Severity severity;
        private String description;
        private BottleneckEvidence evidence;
        private String rootCause;
        private String recommendation;
    }

    public enum BottleneckType {
        SQL_SLOW, LOCK_CONTENTION, CPU_HIGH, MEMORY_HIGH, CONNECTION_POOL_EXHAUSTED
    }

    public enum Severity {
        LOW, MEDIUM, HIGH, CRITICAL
    }

    @Data
    public static class BottleneckEvidence {
        private String sqlHash;
        private String sqlTemplate;
        private Integer p50;
        private Integer p95;
        private Integer p99;
        private Integer affectedRequests;
        private Integer lockWaitP95;
        private Integer lockWaitP99;
    }
}
