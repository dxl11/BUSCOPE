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

/**
 * 风险分析器
 * 
 * <p>分析压测过程中的风险点：
 * <ul>
 *   <li>错误率趋势：检测步骤级错误率是否超过阈值（1%）</li>
 *   <li>延迟退化：检测压测后期延迟是否明显上升（> 1.5倍）</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class RiskAnalyzer {

    @Autowired
    private ApiMetricRepository apiMetricRepository;

    /**
     * 分析执行的风险点
     * 
     * <p>综合多种风险检测算法，识别潜在的性能风险</p>
     * 
     * @param executionId 执行 ID
     * @return 检测到的风险点列表
     */
    public List<RiskPoint> analyzeRisks(Long executionId) {
        List<RiskPoint> risks = new ArrayList<>();
        
        List<ApiMetric> apiMetrics = apiMetricRepository.findByExecutionId(executionId);
        
        // 分析错误率趋势：检测步骤级错误率是否过高
        risks.addAll(analyzeErrorRateTrends(apiMetrics));
        
        // 分析延迟退化：检测压测过程中延迟是否明显上升
        risks.addAll(analyzeLatencyDegradation(apiMetrics));
        
        return risks;
    }

    /**
     * 分析错误率趋势
     * 
     * <p>按步骤分组，计算每个步骤的错误率。
     * 如果错误率 > 1%，则识别为风险点。</p>
     * 
     * @param metrics API 指标列表
     * @return 检测到的错误率风险点列表
     */
    private List<RiskPoint> analyzeErrorRateTrends(List<ApiMetric> metrics) {
        List<RiskPoint> risks = new ArrayList<>();
        
        if (metrics.isEmpty()) {
            return risks;
        }

        // 按步骤 ID 分组
        Map<Long, List<ApiMetric>> byStep = metrics.stream()
                .filter(m -> m.getStepId() != null)
                .collect(Collectors.groupingBy(ApiMetric::getStepId));

        for (Map.Entry<Long, List<ApiMetric>> entry : byStep.entrySet()) {
            List<ApiMetric> stepMetrics = entry.getValue();
            long total = stepMetrics.size();
            // 统计错误请求数：状态码 >= 400
            long errors = stepMetrics.stream()
                    .filter(m -> m.getStatusCode() != null && m.getStatusCode() >= 400)
                    .count();

            double errorRate = (double) errors / total;
            
            // 错误率阈值：1%
            if (errorRate > 0.01) {
                RiskPoint risk = new RiskPoint();
                risk.setRisk(String.format("步骤 %d 错误率过高: %.2f%%", entry.getKey(), errorRate * 100));
                risk.setImpact("可能导致业务功能异常");
                risk.setThreshold(String.format("当前错误率: %.2f%%, 建议阈值: 1%%", errorRate * 100));
                risks.add(risk);
            }
        }

        return risks;
    }

    /**
     * 分析延迟退化
     * 
     * <p>将压测过程分为早期和后期两个阶段，比较平均延迟。
     * 如果后期延迟 > 早期延迟的 1.5 倍，则识别为延迟退化风险。</p>
     * 
     * @param metrics API 指标列表
     * @return 检测到的延迟退化风险点列表
     */
    private List<RiskPoint> analyzeLatencyDegradation(List<ApiMetric> metrics) {
        List<RiskPoint> risks = new ArrayList<>();
        
        // 数据量不足，无法进行趋势分析
        if (metrics.size() < 100) {
            return risks;
        }

        // 将压测过程分为早期和后期两个阶段
        int midPoint = metrics.size() / 2;
        List<ApiMetric> earlyPhase = metrics.subList(0, midPoint);
        List<ApiMetric> latePhase = metrics.subList(midPoint, metrics.size());

        // 计算早期平均延迟
        double earlyAvgLatency = earlyPhase.stream()
                .filter(m -> m.getDurationMs() != null)
                .mapToInt(ApiMetric::getDurationMs)
                .average()
                .orElse(0);

        // 计算后期平均延迟
        double lateAvgLatency = latePhase.stream()
                .filter(m -> m.getDurationMs() != null)
                .mapToInt(ApiMetric::getDurationMs)
                .average()
                .orElse(0);

        // 如果后期延迟 > 早期延迟的 1.5 倍，识别为延迟退化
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

    /**
     * 风险点信息
     */
    @Data
    public static class RiskPoint {
        /** 风险描述 */
        private String risk;
        /** 影响说明 */
        private String impact;
        /** 风险阈值 */
        private String threshold;
    }
}
