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

                // Check for lock wait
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

    private void correlateSystemEvents(Long executionId) {
        List<ApiMetric> apiMetrics = apiMetricRepository.findByExecutionId(executionId);
        List<SystemMetric> systemMetrics = systemMetricRepository.findByExecutionId(executionId);

        for (ApiMetric apiMetric : apiMetrics) {
            if (apiMetric.getRequestId() == null || apiMetric.getStartTime() == null) {
                continue;
            }

            LocalDateTime requestStart = apiMetric.getStartTime();
            LocalDateTime requestEnd = apiMetric.getEndTime() != null ? 
                    apiMetric.getEndTime() : requestStart.plusSeconds(10);

            // Check for GC pauses during request
            for (SystemMetric systemMetric : systemMetrics) {
                if (systemMetric.getMetricTime() == null) {
                    continue;
                }

                if (isTimeOverlap(requestStart, requestEnd, 
                        systemMetric.getMetricTime().minusSeconds(1), 
                        systemMetric.getMetricTime().plusSeconds(1))) {
                    
                    // Check for GC pause
                    if (systemMetric.getGcTimeMs() != null && systemMetric.getGcTimeMs() > 50) {
                        MetricCorrelation correlation = new MetricCorrelation();
                        correlation.setExecutionId(executionId);
                        correlation.setRequestId(apiMetric.getRequestId());
                        correlation.setCorrelationType(MetricCorrelation.CorrelationType.GC_PAUSE);
                        correlation.setCorrelationId(systemMetric.getId());
                        correlation.setImpactMs(systemMetric.getGcTimeMs());
                        correlationRepository.save(correlation);
                    }

                    // Check for high CPU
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

                    // Check for high memory
                    if (systemMetric.getMemoryUsedMb() != null && 
                            systemMetric.getMemoryUsedMb() > 8 * 1024) { // 8GB threshold
                        MetricCorrelation correlation = new MetricCorrelation();
                        correlation.setExecutionId(executionId);
                        correlation.setRequestId(apiMetric.getRequestId());
                        correlation.setCorrelationType(MetricCorrelation.CorrelationType.MEMORY_HIGH);
                        correlation.setCorrelationId(systemMetric.getId());
                        correlation.setImpactMs(100); // Estimated impact
                        correlationRepository.save(correlation);
                    }
                }
            }
        }
    }

    private boolean isTimeOverlap(LocalDateTime start1, LocalDateTime end1,
                                  LocalDateTime start2, LocalDateTime end2) {
        return !start1.isAfter(end2) && !start2.isAfter(end1);
    }

    private int calculateCpuImpact(double cpuUsage) {
        // Simple heuristic: higher CPU usage = more impact
        if (cpuUsage > 90) {
            return 200;
        } else if (cpuUsage > 80) {
            return 100;
        } else {
            return 50;
        }
    }
}
