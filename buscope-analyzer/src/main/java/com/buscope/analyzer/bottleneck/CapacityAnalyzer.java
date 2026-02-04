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

/**
 * 容量分析器
 * 
 * <p>评估系统的容量和扩容效果：
 * <ul>
 *   <li>计算当前容量（TPS）</li>
 *   <li>基于错误率和延迟趋势预估最大容量</li>
 *   <li>识别容量瓶颈</li>
 *   <li>评估扩容效果（垂直扩容 vs 架构优化）</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class CapacityAnalyzer {

    @Autowired
    private ApiMetricRepository apiMetricRepository;

    /**
     * 评估系统容量
     * 
     * <p>基于压测结果评估：
     * <ol>
     *   <li>计算当前 TPS（总请求数 / 持续时间）</li>
     *   <li>根据错误率预估最大容量：
     *       <ul>
     *         <li>错误率 < 1%：可承受 1.2-1.5 倍负载</li>
     *         <li>错误率 < 5%：可承受 1.1-1.2 倍负载</li>
     *         <li>错误率 >= 5%：已接近容量上限</li>
     *       </ul>
     *   </li>
     *   <li>识别瓶颈：P99 延迟 > 1000ms 或错误率 > 5%</li>
     *   <li>评估扩容效果：根据瓶颈类型判断是否需要架构优化</li>
     * </ol></p>
     * 
     * @param executionId 执行 ID
     * @param execution 执行记录对象
     * @return 容量评估结果
     */
    public CapacityAssessment assessCapacity(Long executionId, Execution execution) {
        CapacityAssessment assessment = new CapacityAssessment();
        
        List<ApiMetric> metrics = apiMetricRepository.findByExecutionId(executionId);
        
        if (metrics.isEmpty() || execution.getStartTime() == null || execution.getEndTime() == null) {
            return assessment;
        }

        // 计算当前 TPS（每秒事务数）
        Duration duration = Duration.between(execution.getStartTime(), execution.getEndTime());
        long totalSeconds = duration.getSeconds();
        if (totalSeconds == 0) totalSeconds = 1; // 避免除零
        
        double currentTps = (double) metrics.size() / totalSeconds;
        assessment.setCurrentCapacity(String.format("QPS %.2f", currentTps));

        // 计算错误率，用于预估最大容量
        double errorRate = calculateErrorRate(metrics);
        
        // 根据错误率预估最大容量
        if (errorRate < 0.01) {
            // 低错误率：系统稳定，可以承受更多负载
            assessment.setEstimatedMaxCapacity(String.format("QPS %.2f-%.2f", 
                    currentTps * 1.2, currentTps * 1.5));
        } else if (errorRate < 0.05) {
            // 中等错误率：系统有一定压力，容量提升有限
            assessment.setEstimatedMaxCapacity(String.format("QPS %.2f-%.2f", 
                    currentTps * 1.1, currentTps * 1.2));
        } else {
            // 高错误率：已接近容量上限
            assessment.setEstimatedMaxCapacity(String.format("QPS %.2f-%.2f", 
                    currentTps * 0.9, currentTps * 1.1));
        }

        // 识别容量瓶颈
        List<Integer> latencies = metrics.stream()
                .filter(m -> m.getDurationMs() != null)
                .map(ApiMetric::getDurationMs)
                .sorted()
                .collect(Collectors.toList());

        if (!latencies.isEmpty()) {
            int p99 = latencies.get((int) (latencies.size() * 0.99));
            if (p99 > 1000) {
                // P99 延迟 > 1000ms：响应时间过长
                assessment.setBottleneck("接口响应时间过长");
            } else if (errorRate > 0.05) {
                // 错误率 > 5%：错误率过高
                assessment.setBottleneck("错误率过高");
            } else {
                assessment.setBottleneck("无明显瓶颈");
            }
        }

        // 评估扩容效果
        // 如果错误率高或延迟大，垂直扩容效果有限，需要架构优化
        if (errorRate > 0.05 || (latencies.size() > 0 && 
                latencies.get((int) (latencies.size() * 0.99)) > 2000)) {
            assessment.setScalingEffectiveness("垂直扩容效果有限，需要架构优化");
        } else {
            assessment.setScalingEffectiveness("可以尝试垂直扩容");
        }

        return assessment;
    }

    /**
     * 计算错误率
     * 
     * <p>统计状态码 >= 400 的请求占比</p>
     * 
     * @param metrics API 指标列表
     * @return 错误率（0-1 之间的小数）
     */
    private double calculateErrorRate(List<ApiMetric> metrics) {
        if (metrics.isEmpty()) {
            return 0;
        }
        
        // 统计错误请求数：状态码 >= 400
        long errors = metrics.stream()
                .filter(m -> m.getStatusCode() != null && m.getStatusCode() >= 400)
                .count();
        
        return (double) errors / metrics.size();
    }

    /**
     * 容量评估结果
     */
    @Data
    public static class CapacityAssessment {
        /** 当前容量（如 "QPS 166.7"） */
        private String currentCapacity;
        /** 预估最大容量（如 "QPS 180-200"） */
        private String estimatedMaxCapacity;
        /** 瓶颈说明 */
        private String bottleneck;
        /** 扩容效果评估 */
        private String scalingEffectiveness;
    }
}
