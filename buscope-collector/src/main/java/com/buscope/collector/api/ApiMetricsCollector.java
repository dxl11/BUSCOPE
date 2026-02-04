package com.buscope.collector.api;

import com.buscope.storage.model.ApiMetric;
import com.buscope.storage.repository.ApiMetricRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * API 指标采集器
 * 
 * <p>负责采集和存储 API 请求的性能指标，包括：
 * <ul>
 *   <li>请求开始和结束时间</li>
 *   <li>执行耗时</li>
 *   <li>HTTP 状态码</li>
 *   <li>错误信息</li>
 * </ul>
 * 这些指标用于后续的性能分析和报告生成。</p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class ApiMetricsCollector {

    @Autowired
    private ApiMetricRepository apiMetricRepository;

    /**
     * 记录 API 调用指标
     * 
     * <p>将 API 请求的执行信息保存到数据库，供后续分析使用</p>
     * 
     * @param executionId 执行 ID
     * @param stepId 步骤 ID（场景中的步骤）
     * @param requestId 请求 ID（唯一标识一次业务请求）
     * @param startTime 请求开始时间
     * @param endTime 请求结束时间
     * @param statusCode HTTP 状态码
     * @param errorMessage 错误消息（如果请求失败）
     */
    public void recordApiCall(Long executionId, Long stepId, String requestId,
                             LocalDateTime startTime, LocalDateTime endTime,
                             int statusCode, String errorMessage) {
        try {
            ApiMetric metric = new ApiMetric();
            metric.setExecutionId(executionId);
            metric.setStepId(stepId);
            metric.setRequestId(requestId);
            metric.setStartTime(startTime);
            metric.setEndTime(endTime);
            // 计算执行耗时
            metric.setDurationMs((int) java.time.Duration.between(startTime, endTime).toMillis());
            metric.setStatusCode(statusCode);
            metric.setErrorMessage(errorMessage);

            apiMetricRepository.save(metric);
        } catch (Exception e) {
            log.error("Failed to record API metric", e);
        }
    }
}
