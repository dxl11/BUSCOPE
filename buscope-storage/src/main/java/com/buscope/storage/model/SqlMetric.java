package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "bus_scope_sql_metric")
@Data
@EqualsAndHashCode(of = "id")
public class SqlMetric {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "execution_id", nullable = false)
    private Long executionId;

    @Column(name = "request_id", length = 100)
    private String requestId;

    @Column(name = "sql_hash", length = 64)
    private String sqlHash;

    @Column(name = "sql_template", columnDefinition = "TEXT")
    private String sqlTemplate;

    @Column(name = "start_time", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime startTime;

    @Column(name = "end_time", columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime endTime;

    @Column(name = "duration_ms")
    private Integer durationMs;

    @Column(name = "rows_scanned")
    private Long rowsScanned;

    @Column(name = "rows_returned")
    private Long rowsReturned;

    @Column(name = "index_used", length = 500)
    private String indexUsed;

    @Column(name = "lock_wait_ms")
    private Integer lockWaitMs = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "execution_id", insertable = false, updatable = false)
    private Execution execution;
}
