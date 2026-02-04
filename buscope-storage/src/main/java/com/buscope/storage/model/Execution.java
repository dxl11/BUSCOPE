package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.time.LocalDateTime;
import java.util.Map;

@Entity
@Table(name = "bus_scope_execution")
@Data
@EqualsAndHashCode(of = "id")
public class Execution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scenario_id", nullable = false)
    private Long scenarioId;

    @Column(name = "execution_name", length = 200)
    private String executionName;

    @Column(name = "start_time", columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime startTime;

    @Column(name = "end_time", columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime endTime;

    @Column(length = 20)
    @Enumerated(EnumType.STRING)
    private ExecutionStatus status = ExecutionStatus.RUNNING;

    @Column(columnDefinition = "JSON")
    @Convert(converter = JsonConverter.class)
    private Map<String, Object> config;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scenario_id", insertable = false, updatable = false)
    private Scenario scenario;

    public enum ExecutionStatus {
        RUNNING, COMPLETED, FAILED, CANCELLED
    }
}
