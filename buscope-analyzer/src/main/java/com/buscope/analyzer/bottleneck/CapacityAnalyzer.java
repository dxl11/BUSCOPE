package com.buscope.analyzer.bottleneck;

import com.buscope.storage.model.ApiMetric;
import com.buscope.storage.model.Execution;
import com.buscope.storage.repository.ApiMetricRepository;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Component
@Slf4j
public class CapacityAnalyzer {

    @Autowired
    private ApiMetricRepository apiMetricRepository;

    public CapacityAssessment assessCapacity(Long executionId, Execution execution) {
        CapacityAssessment assessment = new CapacityAssessment();
        
        List<ApiMetric> metrics = apiMetricRepository.findByExecutionId(executionId);
        
        if (metrics.isEmpty() || execution.getStartTime() == null || execution.getEndTime() == null) {
            return assessment;
        }

        // Calculate TPS
        Duration duration = Duration.between(execution.getStartTime(), execution.getEndTime());
        long totalSeconds = duration.getSeconds();
        if (totalSeconds == 0) totalSeconds = 1;
        
        double currentTps = (double) metrics.size() / totalSeconds;
        assessment.setCurrentCapacity(String.format("QPS %.2f", currentTps));

        // Find error rate inflection point
        double errorRate = calculateErrorRate(metrics);
        
        // Estimate max capacity based on error rate and latency trends
        if (errorRate < 0.01) {
            // Low error rate, can potentially handle more load
            assessment.setEstimatedMaxCapacity(String.format("QPS %.2f-%.2f", 
                    currentTps * 1.2, currentTps * 1.5));
        } else if (errorRate < 0.05) {
            // Moderate error rate
            assessment.setEstimatedMaxCapacity(String.format("QPS %.2f-%.2f", 
                    currentTps * 1.1, currentTps * 1.2));
        } else {
            // High error rate, already near capacity
            assessment.setEstimatedMaxCapacity(String.format("QPS %.2f-%.2f", 
                    currentTps * 0.9, currentTps * 1.1));
        }

        // Identify bottleneck
        List<Integer> latencies = metrics.stream()
                .filter(m -> m.getDurationMs() != null)
                .map(ApiMetric::getDurationMs)
                .sorted()
                .collect(Collectors.toList());

        if (!latencies.isEmpty()) {
            int p99 = latencies.get((int) (latencies.size() * 0.99));
            if (p99 > 1000) {
                assessment.setBottleneck("接口响应时间过长");
            } else if (errorRate > 0.05) {
                assessment.setBottleneck("错误率过高");
            } else {
                assessment.setBottleneck("无明显瓶颈");
            }
        }

        // Scaling effectiveness
        if (errorRate > 0.05 || (latencies.size() > 0 && 
                latencies.get((int) (latencies.size() * 0.99)) > 2000)) {
            assessment.setScalingEffectiveness("垂直扩容效果有限，需要架构优化");
        } else {
            assessment.setScalingEffectiveness("可以尝试垂直扩容");
        }

        return assessment;
    }

    private double calculateErrorRate(List<ApiMetric> metrics) {
        if (metrics.isEmpty()) {
            return 0;
        }
        
        long errors = metrics.stream()
                .filter(m -> m.getStatusCode() != null && m.getStatusCode() >= 400)
                .count();
        
        return (double) errors / metrics.size();
    }

    @Data
    public static class CapacityAssessment {
        private String currentCapacity;
        private String estimatedMaxCapacity;
        private String bottleneck;
        private String scalingEffectiveness;
    }
}
