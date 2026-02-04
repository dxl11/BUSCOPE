package com.buscope.analyzer.report;

import com.buscope.analyzer.bottleneck.*;
import com.buscope.analyzer.risk.RiskAnalyzer;
import com.buscope.storage.model.*;
import com.buscope.storage.repository.*;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Component
@Slf4j
public class ReportGenerator {

    @Autowired
    private BottleneckDetector bottleneckDetector;
    
    @Autowired
    private RiskAnalyzer riskAnalyzer;
    
    @Autowired
    private CapacityAnalyzer capacityAnalyzer;
    
    @Autowired
    private ExecutionRepository executionRepository;
    
    @Autowired
    private ApiMetricRepository apiMetricRepository;
    
    @Autowired
    private SystemMetricRepository systemMetricRepository;

    public PerformanceReport generateReport(Long executionId) {
        Execution execution = executionRepository.findById(executionId)
                .orElseThrow(() -> new RuntimeException("Execution not found: " + executionId));

        PerformanceReport report = new PerformanceReport();
        report.setExecutionId(executionId);
        report.setScenarioName(execution.getScenario() != null ? 
                execution.getScenario().getName() : "Unknown");

        // Summary
        report.setSummary(generateSummary(executionId, execution));

        // Bottlenecks
        List<BottleneckDetector.Bottleneck> bottlenecks = bottleneckDetector.detectBottlenecks(executionId);
        report.setBottlenecks(convertBottlenecks(bottlenecks));

        // Risk points
        List<RiskAnalyzer.RiskPoint> risks = riskAnalyzer.analyzeRisks(executionId);
        report.setRiskPoints(convertRiskPoints(risks));

        // System metrics
        report.setSystemMetrics(generateSystemMetrics(executionId));

        // Capacity assessment
        CapacityAnalyzer.CapacityAssessment capacity = capacityAnalyzer.assessCapacity(executionId, execution);
        report.setScalabilityAssessment(convertCapacityAssessment(capacity));

        // Optimization suggestions
        report.setOptimizationSuggestions(generateOptimizationSuggestions(bottlenecks, risks));

        // Step breakdown
        report.setStepBreakdown(generateStepBreakdown(executionId));

        return report;
    }

    private PerformanceReport.Summary generateSummary(Long executionId, Execution execution) {
        PerformanceReport.Summary summary = new PerformanceReport.Summary();
        
        List<ApiMetric> metrics = apiMetricRepository.findByExecutionId(executionId);
        summary.setTotalRequests(metrics.size());

        long successCount = metrics.stream()
                .filter(m -> m.getStatusCode() == null || m.getStatusCode() < 400)
                .count();
        summary.setSuccessRate((double) successCount / metrics.size());

        if (execution.getStartTime() != null && execution.getEndTime() != null) {
            Duration duration = Duration.between(execution.getStartTime(), execution.getEndTime());
            summary.setDuration(formatDuration(duration));
            
            long totalSeconds = duration.getSeconds();
            if (totalSeconds > 0) {
                summary.setAvgTps((double) metrics.size() / totalSeconds);
            }
        }

        List<Integer> latencies = metrics.stream()
                .filter(m -> m.getDurationMs() != null)
                .map(ApiMetric::getDurationMs)
                .sorted()
                .collect(Collectors.toList());

        if (!latencies.isEmpty()) {
            summary.setP95Latency(latencies.get((int) (latencies.size() * 0.95)));
            summary.setP99Latency(latencies.get(Math.min((int) (latencies.size() * 0.99), latencies.size() - 1)));
        }

        return summary;
    }

    private List<PerformanceReport.BottleneckInfo> convertBottlenecks(
            List<BottleneckDetector.Bottleneck> bottlenecks) {
        return bottlenecks.stream().map(b -> {
            PerformanceReport.BottleneckInfo info = new PerformanceReport.BottleneckInfo();
            info.setType(b.getType().name());
            info.setSeverity(b.getSeverity().name());
            info.setDescription(b.getDescription());
            info.setRootCause(b.getRootCause());
            info.setRecommendation(b.getRecommendation());
            
            if (b.getEvidence() != null) {
                PerformanceReport.BottleneckEvidence evidence = new PerformanceReport.BottleneckEvidence();
                evidence.setSqlHash(b.getEvidence().getSqlHash());
                evidence.setSqlTemplate(b.getEvidence().getSqlTemplate());
                evidence.setP50Before(b.getEvidence().getP50());
                evidence.setP50After(b.getEvidence().getP50());
                evidence.setP99After(b.getEvidence().getP99());
                evidence.setAffectedRequests(b.getEvidence().getAffectedRequests());
                evidence.setLockWaitP95(b.getEvidence().getLockWaitP95());
                evidence.setLockWaitP99(b.getEvidence().getLockWaitP99());
                info.setEvidence(evidence);
            }
            
            return info;
        }).collect(Collectors.toList());
    }

    private List<PerformanceReport.RiskPointInfo> convertRiskPoints(
            List<RiskAnalyzer.RiskPoint> risks) {
        return risks.stream().map(r -> {
            PerformanceReport.RiskPointInfo info = new PerformanceReport.RiskPointInfo();
            info.setRisk(r.getRisk());
            info.setImpact(r.getImpact());
            info.setThreshold(r.getThreshold());
            return info;
        }).collect(Collectors.toList());
    }

    private PerformanceReport.SystemMetricsInfo generateSystemMetrics(Long executionId) {
        PerformanceReport.SystemMetricsInfo info = new PerformanceReport.SystemMetricsInfo();
        
        List<SystemMetric> metrics = systemMetricRepository.findByExecutionId(executionId);
        
        if (!metrics.isEmpty()) {
            OptionalDouble maxCpu = metrics.stream()
                    .map(SystemMetric::getCpuUsage)
                    .filter(Objects::nonNull)
                    .mapToDouble(cpu -> cpu.doubleValue())
                    .max();
            if (maxCpu.isPresent()) {
                info.setCpuPeak(maxCpu.getAsDouble());
            }

            OptionalLong maxMemory = metrics.stream()
                    .map(SystemMetric::getMemoryUsedMb)
                    .filter(Objects::nonNull)
                    .mapToLong(m -> m)
                    .max();
            if (maxMemory.isPresent()) {
                info.setMemoryPeak(maxMemory.getAsLong() + "MB");
            }

            List<Integer> gcTimes = metrics.stream()
                    .map(SystemMetric::getGcTimeMs)
                    .filter(Objects::nonNull)
                    .sorted()
                    .collect(Collectors.toList());
            if (!gcTimes.isEmpty()) {
                info.setGcPauseP99(gcTimes.get(Math.min((int) (gcTimes.size() * 0.99), gcTimes.size() - 1)));
            }
        }

        return info;
    }

    private PerformanceReport.ScalabilityAssessmentInfo convertCapacityAssessment(
            CapacityAnalyzer.CapacityAssessment assessment) {
        PerformanceReport.ScalabilityAssessmentInfo info = 
                new PerformanceReport.ScalabilityAssessmentInfo();
        info.setCurrentCapacity(assessment.getCurrentCapacity());
        info.setEstimatedMaxCapacity(assessment.getEstimatedMaxCapacity());
        info.setBottleneck(assessment.getBottleneck());
        info.setScalingEffectiveness(assessment.getScalingEffectiveness());
        return info;
    }

    private List<PerformanceReport.OptimizationSuggestion> generateOptimizationSuggestions(
            List<BottleneckDetector.Bottleneck> bottlenecks,
            List<RiskAnalyzer.RiskPoint> risks) {
        List<PerformanceReport.OptimizationSuggestion> suggestions = new ArrayList<>();
        
        int priority = 0;
        for (BottleneckDetector.Bottleneck bottleneck : bottlenecks) {
            if (bottleneck.getSeverity() == BottleneckDetector.Severity.HIGH ||
                bottleneck.getSeverity() == BottleneckDetector.Severity.CRITICAL) {
                PerformanceReport.OptimizationSuggestion suggestion = 
                        new PerformanceReport.OptimizationSuggestion();
                suggestion.setPriority("P" + priority++);
                suggestion.setAction(generateActionFromBottleneck(bottleneck));
                suggestion.setDetails(generateDetailsFromBottleneck(bottleneck));
                suggestions.add(suggestion);
            }
        }

        return suggestions;
    }

    private String generateActionFromBottleneck(BottleneckDetector.Bottleneck bottleneck) {
        switch (bottleneck.getType()) {
            case SQL_SLOW:
                return "优化SQL执行性能";
            case LOCK_CONTENTION:
                return "优化数据库锁竞争";
            case CPU_HIGH:
                return "优化CPU使用";
            case MEMORY_HIGH:
                return "优化内存使用";
            default:
                return "优化系统性能";
        }
    }

    private String generateDetailsFromBottleneck(BottleneckDetector.Bottleneck bottleneck) {
        if (bottleneck.getRootCause() != null) {
            return bottleneck.getRootCause();
        }
        return "需要进一步分析";
    }

    private List<PerformanceReport.StepBreakdownInfo> generateStepBreakdown(Long executionId) {
        List<ApiMetric> metrics = apiMetricRepository.findByExecutionId(executionId);
        
        Map<Long, List<ApiMetric>> byStep = metrics.stream()
                .filter(m -> m.getStepId() != null)
                .collect(Collectors.groupingBy(ApiMetric::getStepId));

        return byStep.entrySet().stream().map(entry -> {
            List<ApiMetric> stepMetrics = entry.getValue();
            
            List<Integer> latencies = stepMetrics.stream()
                    .filter(m -> m.getDurationMs() != null)
                    .map(ApiMetric::getDurationMs)
                    .sorted()
                    .collect(Collectors.toList());

            PerformanceReport.StepBreakdownInfo info = new PerformanceReport.StepBreakdownInfo();
            info.setStepName("Step " + entry.getKey());
            
            if (!latencies.isEmpty()) {
                info.setAvgLatency((int) latencies.stream().mapToInt(i -> i).average().orElse(0));
                info.setP95Latency(latencies.get((int) (latencies.size() * 0.95)));
                info.setP99Latency(latencies.get(Math.min((int) (latencies.size() * 0.99), latencies.size() - 1)));
            }

            long errors = stepMetrics.stream()
                    .filter(m -> m.getStatusCode() != null && m.getStatusCode() >= 400)
                    .count();
            info.setErrorRate((double) errors / stepMetrics.size());

            return info;
        }).collect(Collectors.toList());
    }

    private String formatDuration(Duration duration) {
        long seconds = duration.getSeconds();
        if (seconds < 60) {
            return seconds + "s";
        } else if (seconds < 3600) {
            return (seconds / 60) + "m";
        } else {
            return (seconds / 3600) + "h";
        }
    }

    @Data
    public static class PerformanceReport {
        private String executionId;
        private String scenarioName;
        private Summary summary;
        private List<BottleneckInfo> bottlenecks;
        private List<RiskPointInfo> riskPoints;
        private SystemMetricsInfo systemMetrics;
        private ScalabilityAssessmentInfo scalabilityAssessment;
        private List<OptimizationSuggestion> optimizationSuggestions;
        private List<StepBreakdownInfo> stepBreakdown;

        @Data
        public static class Summary {
            private Integer totalRequests;
            private Double successRate;
            private String duration;
            private Double avgTps;
            private Integer p95Latency;
            private Integer p99Latency;
        }

        @Data
        public static class BottleneckInfo {
            private String type;
            private String severity;
            private String description;
            private BottleneckEvidence evidence;
            private String rootCause;
            private String recommendation;
        }

        @Data
        public static class BottleneckEvidence {
            private String sqlHash;
            private String sqlTemplate;
            private Integer p50Before;
            private Integer p50After;
            private Integer p99After;
            private Integer affectedRequests;
            private Integer lockWaitP95;
            private Integer lockWaitP99;
        }

        @Data
        public static class RiskPointInfo {
            private String risk;
            private String impact;
            private String threshold;
        }

        @Data
        public static class SystemMetricsInfo {
            private Double cpuPeak;
            private String memoryPeak;
            private Integer gcPauseP99;
            private Integer connectionPoolMaxUsed;
            private Integer connectionPoolSize;
        }

        @Data
        public static class ScalabilityAssessmentInfo {
            private String currentCapacity;
            private String estimatedMaxCapacity;
            private String bottleneck;
            private String scalingEffectiveness;
        }

        @Data
        public static class OptimizationSuggestion {
            private String priority;
            private String action;
            private String details;
        }

        @Data
        public static class StepBreakdownInfo {
            private String stepName;
            private Integer avgLatency;
            private Integer p95Latency;
            private Integer p99Latency;
            private Double errorRate;
            private Integer slowSqlCount;
        }
    }
}
