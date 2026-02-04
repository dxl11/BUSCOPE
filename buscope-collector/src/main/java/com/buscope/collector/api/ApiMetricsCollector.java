package com.buscope.collector.api;

import com.buscope.storage.model.ApiMetric;
import com.buscope.storage.repository.ApiMetricRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@Slf4j
public class ApiMetricsCollector {

    @Autowired
    private ApiMetricRepository apiMetricRepository;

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
            metric.setDurationMs((int) java.time.Duration.between(startTime, endTime).toMillis());
            metric.setStatusCode(statusCode);
            metric.setErrorMessage(errorMessage);

            apiMetricRepository.save(metric);
        } catch (Exception e) {
            log.error("Failed to record API metric", e);
        }
    }
}
