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

/**
 * 报告生成器
 * 
 * <p>负责生成结构化的性能分析报告，整合多个分析模块的结果：
 * <ul>
 *   <li>汇总统计信息（总请求数、成功率、TPS、延迟分位数）</li>
 *   <li>性能瓶颈分析（慢SQL、锁竞争、资源瓶颈）</li>
 *   <li>风险点识别（错误率趋势、延迟退化）</li>
 *   <li>系统指标汇总（CPU、内存、GC）</li>
 *   <li>容量评估（当前容量、预估最大容量、扩容建议）</li>
 *   <li>优化建议（基于瓶颈和风险生成）</li>
 *   <li>步骤级性能分解（每个步骤的详细指标）</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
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

    /**
     * 生成性能分析报告
     * 
     * <p>整合所有分析模块的结果，生成完整的性能报告：
     * <ol>
     *   <li>查询执行记录和场景信息</li>
     *   <li>生成汇总统计（请求数、成功率、TPS、延迟）</li>
     *   <li>检测性能瓶颈（慢SQL、锁竞争、资源瓶颈）</li>
     *   <li>分析风险点（错误率、延迟退化）</li>
     *   <li>汇总系统指标（CPU峰值、内存峰值、GC暂停）</li>
     *   <li>评估容量和扩容效果</li>
     *   <li>生成优化建议</li>
     *   <li>按步骤分解性能指标</li>
     * </ol></p>
     * 
     * @param executionId 执行 ID
     * @return 完整的性能分析报告
     * @throws RuntimeException 如果执行记录不存在
     */
    public PerformanceReport generateReport(Long executionId) {
        // 查询执行记录
        Execution execution = executionRepository.findById(executionId)
                .orElseThrow(() -> new RuntimeException("Execution not found: " + executionId));

        PerformanceReport report = new PerformanceReport();
        report.setExecutionId(executionId);
        report.setScenarioName(execution.getScenario() != null ? 
                execution.getScenario().getName() : "Unknown");

        // 生成汇总统计：总请求数、成功率、TPS、P95/P99延迟
        report.setSummary(generateSummary(executionId, execution));

        // 检测性能瓶颈：慢SQL、锁竞争、资源瓶颈
        List<BottleneckDetector.Bottleneck> bottlenecks = bottleneckDetector.detectBottlenecks(executionId);
        report.setBottlenecks(convertBottlenecks(bottlenecks));

        // 分析风险点：错误率趋势、延迟退化
        List<RiskAnalyzer.RiskPoint> risks = riskAnalyzer.analyzeRisks(executionId);
        report.setRiskPoints(convertRiskPoints(risks));

        // 汇总系统指标：CPU峰值、内存峰值、GC暂停P99
        report.setSystemMetrics(generateSystemMetrics(executionId));

        // 容量评估：当前容量、预估最大容量、扩容效果
        CapacityAnalyzer.CapacityAssessment capacity = capacityAnalyzer.assessCapacity(executionId, execution);
        report.setScalabilityAssessment(convertCapacityAssessment(capacity));

        // 生成优化建议：基于高优先级瓶颈生成
        report.setOptimizationSuggestions(generateOptimizationSuggestions(bottlenecks, risks));

        // 步骤级性能分解：每个步骤的平均延迟、P95/P99、错误率
        report.setStepBreakdown(generateStepBreakdown(executionId));

        return report;
    }

    /**
     * 生成汇总统计信息
     * 
     * <p>计算压测的整体统计指标：
     * <ul>
     *   <li>总请求数：所有 API 请求的总数</li>
     *   <li>成功率：状态码 < 400 的请求占比</li>
     *   <li>平均 TPS：总请求数 / 持续时间</li>
     *   <li>P95/P99 延迟：延迟分位数，反映大部分请求的响应时间</li>
     * </ul></p>
     * 
     * @param executionId 执行 ID
     * @param execution 执行记录对象
     * @return 汇总统计信息
     */
    private PerformanceReport.Summary generateSummary(Long executionId, Execution execution) {
        PerformanceReport.Summary summary = new PerformanceReport.Summary();
        
        // 查询所有 API 指标
        List<ApiMetric> metrics = apiMetricRepository.findByExecutionId(executionId);
        summary.setTotalRequests(metrics.size());

        // 计算成功率：状态码 < 400 视为成功
        long successCount = metrics.stream()
                .filter(m -> m.getStatusCode() == null || m.getStatusCode() < 400)
                .count();
        summary.setSuccessRate((double) successCount / metrics.size());

        // 计算持续时间和平均 TPS
        if (execution.getStartTime() != null && execution.getEndTime() != null) {
            Duration duration = Duration.between(execution.getStartTime(), execution.getEndTime());
            summary.setDuration(formatDuration(duration));
            
            long totalSeconds = duration.getSeconds();
            if (totalSeconds > 0) {
                // TPS = 总请求数 / 持续时间（秒）
                summary.setAvgTps((double) metrics.size() / totalSeconds);
            }
        }

        // 计算延迟分位数：P95 和 P99
        List<Integer> latencies = metrics.stream()
                .filter(m -> m.getDurationMs() != null)
                .map(ApiMetric::getDurationMs)
                .sorted() // 排序后取分位数
                .collect(Collectors.toList());

        if (!latencies.isEmpty()) {
            // P95：95% 的请求延迟小于等于此值
            summary.setP95Latency(latencies.get((int) (latencies.size() * 0.95)));
            // P99：99% 的请求延迟小于等于此值
            summary.setP99Latency(latencies.get(Math.min((int) (latencies.size() * 0.99), latencies.size() - 1)));
        }

        return summary;
    }

    /**
     * 转换瓶颈信息为报告格式
     * 
     * <p>将瓶颈检测器返回的瓶颈对象转换为报告所需的格式，包含证据信息</p>
     * 
     * @param bottlenecks 瓶颈检测器返回的瓶颈列表
     * @return 报告格式的瓶颈信息列表
     */
    private List<PerformanceReport.BottleneckInfo> convertBottlenecks(
            List<BottleneckDetector.Bottleneck> bottlenecks) {
        return bottlenecks.stream().map(b -> {
            PerformanceReport.BottleneckInfo info = new PerformanceReport.BottleneckInfo();
            info.setType(b.getType().name());
            info.setSeverity(b.getSeverity().name());
            info.setDescription(b.getDescription());
            info.setRootCause(b.getRootCause());
            info.setRecommendation(b.getRecommendation());
            
            // 转换证据信息（SQL 哈希、模板、分位数、锁等待等）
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

    /**
     * 转换风险点信息为报告格式
     * 
     * @param risks 风险分析器返回的风险点列表
     * @return 报告格式的风险点信息列表
     */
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

    /**
     * 生成系统指标汇总信息
     * 
     * <p>从系统指标中提取关键统计值：
     * <ul>
     *   <li>CPU 峰值：压测期间的最高 CPU 使用率</li>
     *   <li>内存峰值：压测期间的最高内存使用量</li>
     *   <li>GC 暂停 P99：99% 的 GC 暂停时间小于等于此值</li>
     * </ul></p>
     * 
     * @param executionId 执行 ID
     * @return 系统指标汇总信息
     */
    private PerformanceReport.SystemMetricsInfo generateSystemMetrics(Long executionId) {
        PerformanceReport.SystemMetricsInfo info = new PerformanceReport.SystemMetricsInfo();
        
        List<SystemMetric> metrics = systemMetricRepository.findByExecutionId(executionId);
        
        if (!metrics.isEmpty()) {
            // CPU 峰值：取所有采样点的最大值
            OptionalDouble maxCpu = metrics.stream()
                    .map(SystemMetric::getCpuUsage)
                    .filter(Objects::nonNull)
                    .mapToDouble(cpu -> cpu.doubleValue())
                    .max();
            if (maxCpu.isPresent()) {
                info.setCpuPeak(maxCpu.getAsDouble());
            }

            // 内存峰值：取所有采样点的最大值
            OptionalLong maxMemory = metrics.stream()
                    .map(SystemMetric::getMemoryUsedMb)
                    .filter(Objects::nonNull)
                    .mapToLong(m -> m)
                    .max();
            if (maxMemory.isPresent()) {
                info.setMemoryPeak(maxMemory.getAsLong() + "MB");
            }

            // GC 暂停 P99：计算 GC 暂停时间的 P99 分位数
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

    /**
     * 转换容量评估信息为报告格式
     * 
     * @param assessment 容量分析器返回的容量评估结果
     * @return 报告格式的容量评估信息
     */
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

    /**
     * 生成优化建议
     * 
     * <p>基于高优先级瓶颈（HIGH 或 CRITICAL）生成优化建议，
     * 按优先级排序（P0, P1, P2...）</p>
     * 
     * @param bottlenecks 检测到的瓶颈列表
     * @param risks 检测到的风险点列表
     * @return 优化建议列表，按优先级排序
     */
    private List<PerformanceReport.OptimizationSuggestion> generateOptimizationSuggestions(
            List<BottleneckDetector.Bottleneck> bottlenecks,
            List<RiskAnalyzer.RiskPoint> risks) {
        List<PerformanceReport.OptimizationSuggestion> suggestions = new ArrayList<>();
        
        int priority = 0;
        // 只处理高优先级瓶颈（HIGH 或 CRITICAL）
        for (BottleneckDetector.Bottleneck bottleneck : bottlenecks) {
            if (bottleneck.getSeverity() == BottleneckDetector.Severity.HIGH ||
                bottleneck.getSeverity() == BottleneckDetector.Severity.CRITICAL) {
                PerformanceReport.OptimizationSuggestion suggestion = 
                        new PerformanceReport.OptimizationSuggestion();
                suggestion.setPriority("P" + priority++); // P0, P1, P2...
                suggestion.setAction(generateActionFromBottleneck(bottleneck));
                suggestion.setDetails(generateDetailsFromBottleneck(bottleneck));
                suggestions.add(suggestion);
            }
        }

        return suggestions;
    }

    /**
     * 根据瓶颈类型生成优化动作描述
     * 
     * @param bottleneck 瓶颈对象
     * @return 优化动作描述
     */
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

    /**
     * 根据瓶颈生成优化详情
     * 
     * <p>优先使用瓶颈的根本原因，如果没有则返回默认提示</p>
     * 
     * @param bottleneck 瓶颈对象
     * @return 优化详情描述
     */
    private String generateDetailsFromBottleneck(BottleneckDetector.Bottleneck bottleneck) {
        if (bottleneck.getRootCause() != null) {
            return bottleneck.getRootCause();
        }
        return "需要进一步分析";
    }

    /**
     * 生成步骤级性能分解
     * 
     * <p>按步骤 ID 分组，计算每个步骤的性能指标：
     * <ul>
     *   <li>平均延迟：所有请求的平均响应时间</li>
     *   <li>P95/P99 延迟：延迟分位数</li>
     *   <li>错误率：状态码 >= 400 的请求占比</li>
     * </ul></p>
     * 
     * @param executionId 执行 ID
     * @return 每个步骤的性能分解信息列表
     */
    private List<PerformanceReport.StepBreakdownInfo> generateStepBreakdown(Long executionId) {
        List<ApiMetric> metrics = apiMetricRepository.findByExecutionId(executionId);
        
        // 按步骤 ID 分组
        Map<Long, List<ApiMetric>> byStep = metrics.stream()
                .filter(m -> m.getStepId() != null)
                .collect(Collectors.groupingBy(ApiMetric::getStepId));

        return byStep.entrySet().stream().map(entry -> {
            List<ApiMetric> stepMetrics = entry.getValue();
            
            // 提取延迟并排序
            List<Integer> latencies = stepMetrics.stream()
                    .filter(m -> m.getDurationMs() != null)
                    .map(ApiMetric::getDurationMs)
                    .sorted()
                    .collect(Collectors.toList());

            PerformanceReport.StepBreakdownInfo info = new PerformanceReport.StepBreakdownInfo();
            info.setStepName("Step " + entry.getKey());
            
            if (!latencies.isEmpty()) {
                // 计算平均延迟
                info.setAvgLatency((int) latencies.stream().mapToInt(i -> i).average().orElse(0));
                // 计算 P95 延迟
                info.setP95Latency(latencies.get((int) (latencies.size() * 0.95)));
                // 计算 P99 延迟
                info.setP99Latency(latencies.get(Math.min((int) (latencies.size() * 0.99), latencies.size() - 1)));
            }

            // 计算错误率：状态码 >= 400 视为错误
            long errors = stepMetrics.stream()
                    .filter(m -> m.getStatusCode() != null && m.getStatusCode() >= 400)
                    .count();
            info.setErrorRate((double) errors / stepMetrics.size());

            return info;
        }).collect(Collectors.toList());
    }

    /**
     * 格式化持续时间
     * 
     * <p>将 Duration 对象格式化为易读的字符串：
     * <ul>
     *   <li>< 60秒：显示为 "Xs"</li>
     *   <li>< 3600秒：显示为 "Xm"</li>
     *   <li>>= 3600秒：显示为 "Xh"</li>
     * </ul></p>
     * 
     * @param duration 持续时间对象
     * @return 格式化后的字符串
     */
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

    /**
     * 性能分析报告
     * 
     * <p>包含压测执行的所有分析结果，用于生成最终的性能报告</p>
     */
    @Data
    public static class PerformanceReport {
        /** 执行 ID */
        private Long executionId;
        /** 场景名称 */
        private String scenarioName;
        /** 汇总统计信息 */
        private Summary summary;
        /** 性能瓶颈列表 */
        private List<BottleneckInfo> bottlenecks;
        /** 风险点列表 */
        private List<RiskPointInfo> riskPoints;
        /** 系统指标汇总 */
        private SystemMetricsInfo systemMetrics;
        /** 容量评估信息 */
        private ScalabilityAssessmentInfo scalabilityAssessment;
        /** 优化建议列表 */
        private List<OptimizationSuggestion> optimizationSuggestions;
        /** 步骤级性能分解 */
        private List<StepBreakdownInfo> stepBreakdown;

        /**
         * 汇总统计信息
         */
        @Data
        public static class Summary {
            /** 总请求数 */
            private Integer totalRequests;
            /** 成功率（0-1之间的小数） */
            private Double successRate;
            /** 持续时间（格式化字符串，如 "5m"） */
            private String duration;
            /** 平均 TPS（每秒事务数） */
            private Double avgTps;
            /** P95 延迟（毫秒） */
            private Integer p95Latency;
            /** P99 延迟（毫秒） */
            private Integer p99Latency;
        }

        /**
         * 性能瓶颈信息
         */
        @Data
        public static class BottleneckInfo {
            /** 瓶颈类型（SQL_SLOW、LOCK_CONTENTION等） */
            private String type;
            /** 严重程度（LOW、MEDIUM、HIGH、CRITICAL） */
            private String severity;
            /** 瓶颈描述 */
            private String description;
            /** 瓶颈证据（SQL信息、分位数等） */
            private BottleneckEvidence evidence;
            /** 根本原因分析 */
            private String rootCause;
            /** 优化建议 */
            private String recommendation;
        }

        /**
         * 瓶颈证据信息
         */
        @Data
        public static class BottleneckEvidence {
            /** SQL 哈希值（用于识别相同 SQL） */
            private String sqlHash;
            /** SQL 模板（去参数化后的 SQL） */
            private String sqlTemplate;
            /** P50 延迟（毫秒） */
            private Integer p50Before;
            /** P50 延迟（毫秒，与 p50Before 相同） */
            private Integer p50After;
            /** P99 延迟（毫秒） */
            private Integer p99After;
            /** 受影响的请求数 */
            private Integer affectedRequests;
            /** 锁等待 P95（毫秒） */
            private Integer lockWaitP95;
            /** 锁等待 P99（毫秒） */
            private Integer lockWaitP99;
        }

        /**
         * 风险点信息
         */
        @Data
        public static class RiskPointInfo {
            /** 风险描述 */
            private String risk;
            /** 影响说明 */
            private String impact;
            /** 风险阈值 */
            private String threshold;
        }

        /**
         * 系统指标汇总信息
         */
        @Data
        public static class SystemMetricsInfo {
            /** CPU 峰值使用率（百分比） */
            private Double cpuPeak;
            /** 内存峰值使用量（如 "8192MB"） */
            private String memoryPeak;
            /** GC 暂停 P99（毫秒） */
            private Integer gcPauseP99;
            /** 连接池最大使用数 */
            private Integer connectionPoolMaxUsed;
            /** 连接池大小 */
            private Integer connectionPoolSize;
        }

        /**
         * 容量评估信息
         */
        @Data
        public static class ScalabilityAssessmentInfo {
            /** 当前容量（如 "QPS 166.7"） */
            private String currentCapacity;
            /** 预估最大容量（如 "QPS 180-200"） */
            private String estimatedMaxCapacity;
            /** 瓶颈说明 */
            private String bottleneck;
            /** 扩容效果评估 */
            private String scalingEffectiveness;
        }

        /**
         * 优化建议
         */
        @Data
        public static class OptimizationSuggestion {
            /** 优先级（P0、P1、P2...） */
            private String priority;
            /** 优化动作 */
            private String action;
            /** 优化详情 */
            private String details;
        }

        /**
         * 步骤级性能分解信息
         */
        @Data
        public static class StepBreakdownInfo {
            /** 步骤名称 */
            private String stepName;
            /** 平均延迟（毫秒） */
            private Integer avgLatency;
            /** P95 延迟（毫秒） */
            private Integer p95Latency;
            /** P99 延迟（毫秒） */
            private Integer p99Latency;
            /** 错误率（0-1之间的小数） */
            private Double errorRate;
            /** 慢 SQL 数量 */
            private Integer slowSqlCount;
        }
    }
}
