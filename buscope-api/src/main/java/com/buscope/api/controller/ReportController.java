package com.buscope.api.controller;

import com.buscope.analyzer.report.ReportGenerator;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 报告查询 Controller
 * 
 * <p>提供性能分析报告的查询接口：
 * <ul>
 *   <li>查询报告：根据执行 ID 生成并返回完整的性能分析报告</li>
 * </ul>
 * 
 * 报告包含汇总统计、性能瓶颈、风险点、系统指标、容量评估、优化建议等完整信息。</p>
 * 
 * @author BUSCOPE
 */
@RestController
@RequestMapping("/api/reports")
@Slf4j
public class ReportController {

    @Autowired
    private ReportGenerator reportGenerator;

    /**
     * 获取性能分析报告
     * 
     * <p>根据执行 ID 生成完整的性能分析报告，包括：
     * <ul>
     *   <li>汇总统计（总请求数、成功率、TPS、延迟分位数）</li>
     *   <li>性能瓶颈（慢SQL、锁竞争、资源瓶颈）</li>
     *   <li>风险点（错误率趋势、延迟退化）</li>
     *   <li>系统指标（CPU峰值、内存峰值、GC暂停）</li>
     *   <li>容量评估（当前容量、预估最大容量、扩容建议）</li>
     *   <li>优化建议（基于瓶颈生成的优化方案）</li>
     *   <li>步骤级性能分解（每个步骤的详细指标）</li>
     * </ul></p>
     * 
     * @param executionId 执行 ID
     * @return 性能分析报告，或错误信息
     */
    @GetMapping("/executions/{executionId}")
    public ResponseEntity<?> getReport(@PathVariable Long executionId) {
        try {
            ReportGenerator.PerformanceReport report = reportGenerator.generateReport(executionId);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("Failed to generate report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    /**
     * 错误响应对象
     */
    @Data
    public static class ErrorResponse {
        /** 错误消息 */
        private String error;

        public ErrorResponse(String error) {
            this.error = error;
        }
    }
}
