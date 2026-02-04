package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.time.LocalDateTime;

/**
 * SQL 执行指标实体
 * 
 * <p>对应数据库表 bus_scope_sql_metric，记录每个 SQL 语句的执行指标。
 * 通过 request_id 可以关联到对应的 API 请求，实现端到端的性能追踪。</p>
 * 
 * @author BUSCOPE
 */
@Entity
@Table(name = "bus_scope_sql_metric")
@Data
@EqualsAndHashCode(of = "id")
public class SqlMetric {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联的执行 ID */
    @Column(name = "execution_id", nullable = false)
    private Long executionId;

    /** 关联的请求 ID（用于关联到 API 请求） */
    @Column(name = "request_id", length = 100)
    private String requestId;

    /** SQL 哈希值（去参数化后的 SQL 的哈希，用于识别相同 SQL） */
    @Column(name = "sql_hash", length = 64)
    private String sqlHash;

    /** SQL 模板（去参数化后的 SQL，用于慢 SQL 分析） */
    @Column(name = "sql_template", columnDefinition = "TEXT")
    private String sqlTemplate;

    /** SQL 开始执行时间（微秒精度） */
    @Column(name = "start_time", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime startTime;

    /** SQL 结束执行时间（微秒精度） */
    @Column(name = "end_time", columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime endTime;

    /** SQL 执行耗时（毫秒） */
    @Column(name = "duration_ms")
    private Integer durationMs;

    /** 扫描行数（需要 EXPLAIN 获取，当前未实现） */
    @Column(name = "rows_scanned")
    private Long rowsScanned;

    /** 返回行数（SELECT 查询）或影响行数（UPDATE/INSERT/DELETE） */
    @Column(name = "rows_returned")
    private Long rowsReturned;

    /** 使用的索引（需要 EXPLAIN 获取，当前未实现） */
    @Column(name = "index_used", length = 500)
    private String indexUsed;

    /** 锁等待时间（毫秒），用于检测锁竞争 */
    @Column(name = "lock_wait_ms")
    private Integer lockWaitMs = 0;

    /** 关联的执行对象（懒加载） */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "execution_id", insertable = false, updatable = false)
    private Execution execution;
}
