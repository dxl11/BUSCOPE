package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 压测执行记录实体
 * 
 * <p>对应数据库表 bus_scope_execution，记录每次压测执行的元信息。
 * 一个场景可以执行多次，每次执行生成一条记录。</p>
 * 
 * @author BUSCOPE
 */
@Entity
@Table(name = "bus_scope_execution")
@Data
@EqualsAndHashCode(of = "id")
public class Execution {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联的场景 ID */
    @Column(name = "scenario_id", nullable = false)
    private Long scenarioId;

    /** 执行名称（用户自定义或自动生成） */
    @Column(name = "execution_name", length = 200)
    private String executionName;

    /** 开始时间（微秒精度） */
    @Column(name = "start_time", columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime startTime;

    /** 结束时间（微秒精度） */
    @Column(name = "end_time", columnDefinition = "TIMESTAMP(6)")
    private LocalDateTime endTime;

    /** 执行状态 */
    @Column(length = 20)
    @Enumerated(EnumType.STRING)
    private ExecutionStatus status = ExecutionStatus.RUNNING;

    /** 执行配置（JSON 格式，包含并发数、持续时间等） */
    @Column(columnDefinition = "JSON")
    @Convert(converter = JsonConverter.class)
    private Map<String, Object> config;

    /** 关联的场景对象（懒加载） */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scenario_id", insertable = false, updatable = false)
    private Scenario scenario;

    /**
     * 执行状态枚举
     */
    public enum ExecutionStatus {
        /** 运行中 */
        RUNNING, 
        /** 已完成 */
        COMPLETED, 
        /** 执行失败 */
        FAILED, 
        /** 已取消 */
        CANCELLED
    }
}
