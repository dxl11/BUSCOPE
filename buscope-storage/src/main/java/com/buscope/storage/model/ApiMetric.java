package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.time.LocalDateTime;

/**
 * API 请求指标实体
 * 
 * <p>对应数据库表 bus_scope_api_metric，记录每个 API 请求的执行指标。
 * 通过 request_id 可以关联同一业务请求的所有 SQL 执行记录。</p>
 * 
 * @author BUSCOPE
 */
@Entity
@Table(name = "bus_scope_api_metric")
@Data
@EqualsAndHashCode(of = "id")
public class ApiMetric {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联的执行 ID */
    @Column(name = "execution_id", nullable = false)
    private Long executionId;

    /** 关联的步骤 ID（场景中的步骤） */
    @Column(name = "step_id")
    private Long stepId;

    /** 请求 ID（唯一标识一次业务请求，用于关联 SQL 指标） */
    @Column(name = "request_id", nullable = false, length = 100)
    private String requestId;

    /** 请求开始时间（微秒精度） */
    @Column(name = "start_time", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime startTime;

    /** 请求结束时间（微秒精度） */
    @Column(name = "end_time", columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime endTime;

    /** 执行耗时（毫秒） */
    @Column(name = "duration_ms")
    private Integer durationMs;

    /** HTTP 状态码 */
    @Column(name = "status_code")
    private Integer statusCode;

    /** 错误消息（如果请求失败） */
    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    /** 关联的执行对象（懒加载） */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "execution_id", insertable = false, updatable = false)
    private Execution execution;
}
