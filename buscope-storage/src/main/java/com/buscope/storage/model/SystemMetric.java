package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "bus_scope_system_metric")
@Data
@EqualsAndHashCode(of = "id")
public class SystemMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "execution_id", nullable = false)
    private Long executionId;

    @Column(name = "metric_time", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime metricTime;

    @Column(name = "cpu_usage", precision = 5, scale = 2)
    private BigDecimal cpuUsage;

    @Column(name = "memory_used_mb")
    private Long memoryUsedMb;

    @Column(name = "gc_count")
    private Integer gcCount = 0;

    @Column(name = "gc_time_ms")
    private Integer gcTimeMs = 0;

    @Column(name = "thread_count")
    private Integer threadCount;

    @Column(name = "connection_pool_active")
    private Integer connectionPoolActive;

    @Column(name = "connection_pool_idle")
    private Integer connectionPoolIdle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "execution_id", insertable = false, updatable = false)
    private Execution execution;
}
