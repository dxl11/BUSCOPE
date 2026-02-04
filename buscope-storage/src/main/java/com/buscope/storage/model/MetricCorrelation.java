package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;

@Entity
@Table(name = "bus_scope_metric_correlation")
@Data
@EqualsAndHashCode(of = "id")
public class MetricCorrelation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "execution_id", nullable = false)
    private Long executionId;

    @Column(name = "request_id", nullable = false, length = 100)
    private String requestId;

    @Column(name = "correlation_type", nullable = false, length = 50)
    @Enumerated(EnumType.STRING)
    private CorrelationType correlationType;

    @Column(name = "correlation_id")
    private Long correlationId;

    @Column(name = "impact_ms")
    private Integer impactMs;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "execution_id", insertable = false, updatable = false)
    private Execution execution;

    public enum CorrelationType {
        SQL_SLOW, GC_PAUSE, LOCK_WAIT, CPU_HIGH, MEMORY_HIGH, CONNECTION_POOL_EXHAUSTED
    }
}
