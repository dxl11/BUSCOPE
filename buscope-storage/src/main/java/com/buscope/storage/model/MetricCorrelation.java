package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;

/**
 * 指标关联实体
 * 
 * <p>对应数据库表 bus_scope_metric_correlation，建立不同指标之间的关联关系。
 * 用于回答"一次接口超时是由哪个 SQL、哪次 GC、哪个锁等待导致的"这类问题。</p>
 * 
 * @author BUSCOPE
 */
@Entity
@Table(name = "bus_scope_metric_correlation")
@Data
@EqualsAndHashCode(of = "id")
public class MetricCorrelation {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联的执行 ID */
    @Column(name = "execution_id", nullable = false)
    private Long executionId;

    /** 关联的请求 ID（用于关联到 API 请求） */
    @Column(name = "request_id", nullable = false, length = 100)
    private String requestId;

    /** 关联类型 */
    @Column(name = "correlation_type", nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private CorrelationType correlationType;

    /** 关联的指标记录 ID（SQL 指标 ID、系统指标 ID 等） */
    @Column(name = "correlation_id")
    private Long correlationId;

    /** 影响时长（毫秒），表示该事件对请求的影响程度 */
    @Column(name = "impact_ms")
    private Integer impactMs;

    /** 关联的执行对象（懒加载） */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "execution_id", insertable = false, updatable = false)
    private Execution execution;

    /**
     * 关联类型枚举
     */
    public enum CorrelationType {
        /** 慢 SQL：SQL 执行时间过长 */
        SQL_SLOW, 
        /** GC 暂停：GC 导致请求延迟 */
        GC_PAUSE, 
        /** 锁等待：数据库锁竞争导致延迟 */
        LOCK_WAIT, 
        /** CPU 高：CPU 使用率过高 */
        CPU_HIGH, 
        /** 内存高：内存使用率过高 */
        MEMORY_HIGH, 
        /** 连接池耗尽：数据库连接池不足 */
        CONNECTION_POOL_EXHAUSTED
    }
}
