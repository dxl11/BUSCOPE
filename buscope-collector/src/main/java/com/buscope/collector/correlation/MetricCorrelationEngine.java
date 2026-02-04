package com.buscope.collector.correlation;

import com.buscope.storage.model.*;
import com.buscope.storage.repository.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 指标关联引擎
 * 
 * <p>负责建立不同指标之间的关联关系，包括：
 * <ul>
 *   <li>通过 request_id 关联同一业务请求的 API 和 SQL 指标</li>
 *   <li>通过时间窗口关联系统事件（GC、CPU、内存）与请求</li>
 *   <li>识别慢 SQL、锁等待、GC 暂停等性能问题</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class MetricCorrelationEngine {

    @Autowired
    private ApiMetricRepository apiMetricRepository;
    
    @Autowired
    private SqlMetricRepository sqlMetricRepository;
    
    @Autowired
    private SystemMetricRepository systemMetricRepository;
    
    @Autowired
    private MetricCorrelationRepository correlationRepository;

    /**
     * 关联执行的所有指标
     * 
     * <p>对指定执行的所有指标进行关联分析，建立指标之间的因果关系</p>
     * 
     * @param executionId 执行 ID
     */
    public void correlateExecution(Long executionId) {
        // 通过 request_id 关联 SQL 指标与 API 指标
        correlateSqlWithApi(executionId);
        
        // 通过时间窗口关联系统事件与请求
        correlateSystemEvents(executionId);
    }

    /**
     * 关联 SQL 指标与 API 指标
     * 
     * <p>通过 request_id 找到同一业务请求的所有 SQL 执行记录，
     * 识别慢 SQL 和锁等待问题，建立关联关系</p>
     * 
     * @param executionId 执行 ID
     */
    private void correlateSqlWithApi(Long executionId) {
        List<ApiMetric> apiMetrics = apiMetricRepository.findByExecutionId(executionId);
        
        for (ApiMetric apiMetric : apiMetrics) {
            if (apiMetric.getRequestId() == null) {
                continue;
            }

            // 查找同一请求的所有 SQL 执行记录
            List<SqlMetric> sqlMetrics = sqlMetricRepository.findByRequestId(apiMetric.getRequestId());
            
            for (SqlMetric sqlMetric : sqlMetrics) {
                // 检测慢 SQL：执行时间超过 100ms
                if (sqlMetric.getDurationMs() != null && sqlMetric.getDurationMs() > 100) {
                    MetricCorrelation correlation = new MetricCorrelation();
                    correlation.setExecutionId(executionId);
                    correlation.setRequestId(apiMetric.getRequestId());
                    correlation.setCorrelationType(MetricCorrelation.CorrelationType.SQL_SLOW);
                    correlation.setCorrelationId(sqlMetric.getId());
                    correlation.setImpactMs(sqlMetric.getDurationMs());
                    correlationRepository.save(correlation);
                }

                // 检测锁等待：锁等待时间超过 10ms
                if (sqlMetric.getLockWaitMs() != null && sqlMetric.getLockWaitMs() > 10) {
                    MetricCorrelation correlation = new MetricCorrelation();
                    correlation.setExecutionId(executionId);
                    correlation.setRequestId(apiMetric.getRequestId());
                    correlation.setCorrelationType(MetricCorrelation.CorrelationType.LOCK_WAIT);
                    correlation.setCorrelationId(sqlMetric.getId());
                    correlation.setImpactMs(sqlMetric.getLockWaitMs());
                    correlationRepository.save(correlation);
                }
            }
        }
    }

    /**
     * 关联系统事件与请求
     * 
     * <p>通过时间窗口关联系统指标（GC、CPU、内存）与 API 请求。
     * 如果系统事件发生在请求执行期间，建立关联关系。</p>
     * 
     * @param executionId 执行 ID
     */
    private void correlateSystemEvents(Long executionId) {
        List<ApiMetric> apiMetrics = apiMetricRepository.findByExecutionId(executionId);
        List<SystemMetric> systemMetrics = systemMetricRepository.findByExecutionId(executionId);

        for (ApiMetric apiMetric : apiMetrics) {
            if (apiMetric.getRequestId() == null || apiMetric.getStartTime() == null) {
                continue;
            }

            // 确定请求的时间窗口
            LocalDateTime requestStart = apiMetric.getStartTime();
            LocalDateTime requestEnd = apiMetric.getEndTime() != null ? 
                    apiMetric.getEndTime() : requestStart.plusSeconds(10); // 如果没有结束时间，假设 10 秒超时

            // 检查请求执行期间的系统事件
            for (SystemMetric systemMetric : systemMetrics) {
                if (systemMetric.getMetricTime() == null) {
                    continue;
                }

                // 判断系统事件时间窗口是否与请求时间窗口重叠（±1 秒容差）
                if (isTimeOverlap(requestStart, requestEnd, 
                        systemMetric.getMetricTime().minusSeconds(1), 
                        systemMetric.getMetricTime().plusSeconds(1))) {
                    
                    // 检测 GC 暂停：GC 耗时 > 50ms
                    if (systemMetric.getGcTimeMs() != null && systemMetric.getGcTimeMs() > 50) {
                        MetricCorrelation correlation = new MetricCorrelation();
                        correlation.setExecutionId(executionId);
                        correlation.setRequestId(apiMetric.getRequestId());
                        correlation.setCorrelationType(MetricCorrelation.CorrelationType.GC_PAUSE);
                        correlation.setCorrelationId(systemMetric.getId());
                        correlation.setImpactMs(systemMetric.getGcTimeMs());
                        correlationRepository.save(correlation);
                    }

                    // 检测 CPU 高：CPU 使用率 > 80%
                    if (systemMetric.getCpuUsage() != null && 
                            systemMetric.getCpuUsage().doubleValue() > 80) {
                        MetricCorrelation correlation = new MetricCorrelation();
                        correlation.setExecutionId(executionId);
                        correlation.setRequestId(apiMetric.getRequestId());
                        correlation.setCorrelationType(MetricCorrelation.CorrelationType.CPU_HIGH);
                        correlation.setCorrelationId(systemMetric.getId());
                        correlation.setImpactMs(calculateCpuImpact(systemMetric.getCpuUsage().doubleValue()));
                        correlationRepository.save(correlation);
                    }

                    // 检测内存高：内存使用量 > 8GB
                    if (systemMetric.getMemoryUsedMb() != null && 
                            systemMetric.getMemoryUsedMb() > 8 * 1024) {
                        MetricCorrelation correlation = new MetricCorrelation();
                        correlation.setExecutionId(executionId);
                        correlation.setRequestId(apiMetric.getRequestId());
                        correlation.setCorrelationType(MetricCorrelation.CorrelationType.MEMORY_HIGH);
                        correlation.setCorrelationId(systemMetric.getId());
                        correlation.setImpactMs(100); // 预估影响时长
                        correlationRepository.save(correlation);
                    }
                }
            }
        }
    }

    /**
     * 判断两个时间窗口是否重叠
     * 
     * <p>用于判断系统事件是否发生在请求执行期间</p>
     * 
     * @param start1 第一个时间窗口的开始时间
     * @param end1 第一个时间窗口的结束时间
     * @param start2 第二个时间窗口的开始时间
     * @param end2 第二个时间窗口的结束时间
     * @return 如果时间窗口重叠返回 true
     */
    private boolean isTimeOverlap(LocalDateTime start1, LocalDateTime end1,
                                  LocalDateTime start2, LocalDateTime end2) {
        return !start1.isAfter(end2) && !start2.isAfter(end1);
    }

    /**
     * 计算 CPU 使用率对请求的影响时长
     * 
     * <p>简单的启发式算法：CPU 使用率越高，影响越大</p>
     * 
     * @param cpuUsage CPU 使用率（百分比）
     * @return 预估的影响时长（毫秒）
     */
    private int calculateCpuImpact(double cpuUsage) {
        // 简单的启发式：CPU 使用率越高，影响越大
        if (cpuUsage > 90) {
            return 200; // CPU > 90%：高影响
        } else if (cpuUsage > 80) {
            return 100; // CPU > 80%：中等影响
        } else {
            return 50;  // CPU <= 80%：低影响
        }
    }
}
