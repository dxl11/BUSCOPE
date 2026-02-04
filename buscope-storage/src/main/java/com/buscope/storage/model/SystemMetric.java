package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 系统指标实体
 * 
 * <p>对应数据库表 bus_scope_system_metric，记录系统级性能指标的快照。
 * 按时间窗口采集（默认每 5 秒），用于分析系统资源使用情况和性能瓶颈。</p>
 * 
 * @author BUSCOPE
 */
@Entity
@Table(name = "bus_scope_system_metric")
@Data
@EqualsAndHashCode(of = "id")
public class SystemMetric {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联的执行 ID */
    @Column(name = "execution_id", nullable = false)
    private Long executionId;

    /** 指标采集时间（微秒精度） */
    @Column(name = "metric_time", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime metricTime;

    /** CPU 使用率（百分比，0-100） */
    @Column(name = "cpu_usage", precision = 5, scale = 2)
    private BigDecimal cpuUsage;

    /** 内存使用量（MB） */
    @Column(name = "memory_used_mb")
    private Long memoryUsedMb;

    /** GC 次数（累计） */
    @Column(name = "gc_count")
    private Integer gcCount = 0;

    /** GC 耗时（毫秒，累计） */
    @Column(name = "gc_time_ms")
    private Integer gcTimeMs = 0;

    /** 线程数（当前活跃线程数） */
    @Column(name = "thread_count")
    private Integer threadCount;

    /** 连接池活跃连接数 */
    @Column(name = "connection_pool_active")
    private Integer connectionPoolActive;

    /** 连接池空闲连接数 */
    @Column(name = "connection_pool_idle")
    private Integer connectionPoolIdle;

    /** 关联的执行对象（懒加载） */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "execution_id", insertable = false, updatable = false)
    private Execution execution;
}
