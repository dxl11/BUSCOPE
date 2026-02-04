package com.buscope.analyzer.risk;

import com.buscope.storage.model.ApiMetric;
import com.buscope.storage.repository.ApiMetricRepository;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@Slf4j
public class RiskAnalyzer {

    @Autowired
    private ApiMetricRepository apiMetricRepository;

    public List<RiskPoint> analyzeRisks(Long executionId) {
        List<RiskPoint> risks = new ArrayList<>();
        
        List<ApiMetric> apiMetrics = apiMetricRepository.findByExecutionId(executionId);
        
        // Analyze error rate trends
        risks.addAll(analyzeErrorRateTrends(apiMetrics));
        
        // Analyze latency degradation
        risks.addAll(analyzeLatencyDegradation(apiMetrics));
        
        return risks;
    }

    private List<RiskPoint> analyzeErrorRateTrends(List<ApiMetric> metrics) {
        List<RiskPoint> risks = new ArrayList<>();
        
        if (metrics.isEmpty()) {
            return risks;
        }

        // Group by step
        Map<Long, List<ApiMetric>> byStep = metrics.stream()
                .filter(m -> m.getStepId() != null)
                .collect(Collectors.groupingBy(ApiMetric::getStepId));

        for (Map.Entry<Long, List<ApiMetric>> entry : byStep.entrySet()) {
            List<ApiMetric> stepMetrics = entry.getValue();
            long total = stepMetrics.size();
            long errors = stepMetrics.stream()
                    .filter(m -> m.getStatusCode() != null && m.getStatusCode() >= 400)
                    .count();

            double errorRate = (double) errors / total;
            
            if (errorRate > 0.01) { // 1% error rate threshold
                RiskPoint risk = new RiskPoint();
                risk.setRisk(String.format("步骤 %d 错误率过高: %.2f%%", entry.getKey(), errorRate * 100));
                risk.setImpact("可能导致业务功能异常");
                risk.setThreshold(String.format("当前错误率: %.2f%%, 建议阈值: 1%%", errorRate * 100));
                risks.add(risk);
            }
        }

        return risks;
    }

    private List<RiskPoint> analyzeLatencyDegradation(List<ApiMetric> metrics) {
        List<RiskPoint> risks = new ArrayList<>();
        
        if (metrics.size() < 100) {
            return risks; // Not enough data
        }

        // Split into early and late phases
        int midPoint = metrics.size() / 2;
        List<ApiMetric> earlyPhase = metrics.subList(0, midPoint);
        List<ApiMetric> latePhase = metrics.subList(midPoint, metrics.size());

        double earlyAvgLatency = earlyPhase.stream()
                .filter(m -> m.getDurationMs() != null)
                .mapToInt(ApiMetric::getDurationMs)
                .average()
                .orElse(0);

        double lateAvgLatency = latePhase.stream()
                .filter(m -> m.getDurationMs() != null)
                .mapToInt(ApiMetric::getDurationMs)
                .average()
                .orElse(0);

        if (lateAvgLatency > earlyAvgLatency * 1.5) {
            RiskPoint risk = new RiskPoint();
            risk.setRisk("接口延迟明显上升");
            risk.setImpact("用户体验下降，可能导致超时");
            risk.setThreshold(String.format("早期平均延迟: %.2fms, 后期平均延迟: %.2fms", 
                    earlyAvgLatency, lateAvgLatency));
            risks.add(risk);
        }

        return risks;
    }

    @Data
    public static class RiskPoint {
        private String risk;
        private String impact;
        private String threshold;
    }
}
