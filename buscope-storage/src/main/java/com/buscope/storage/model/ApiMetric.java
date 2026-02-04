package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "bus_scope_api_metric")
@Data
@EqualsAndHashCode(of = "id")
public class ApiMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "execution_id", nullable = false)
    private Long executionId;

    @Column(name = "step_id")
    private Long stepId;

    @Column(name = "request_id", nullable = false, length = 100)
    private String requestId;

    @Column(name = "start_time", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime startTime;

    @Column(name = "end_time", columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime endTime;

    @Column(name = "duration_ms")
    private Integer durationMs;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "execution_id", insertable = false, updatable = false)
    private Execution execution;
}
