package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.util.Map;

/**
 * 场景步骤实体
 * 
 * <p>对应数据库表 bus_scope_scenario_step，存储场景中的步骤定义。
 * 一个场景包含多个步骤，步骤之间可以有依赖关系。</p>
 * 
 * @author BUSCOPE
 */
@Entity
@Table(name = "bus_scope_scenario_step")
@Data
@EqualsAndHashCode(of = "id")
public class ScenarioStep {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 关联的场景 ID */
    @Column(name = "scenario_id", nullable = false)
    private Long scenarioId;

    /** 步骤顺序（用于确定执行顺序） */
    @Column(name = "step_order", nullable = false)
    private Integer stepOrder;

    /** 步骤类型（API、SQL、CONDITION、LOOP 等） */
    @Column(name = "step_type", nullable = false, length = 50)
    private String stepType;

    /** 步骤配置（JSON 格式，包含 URL、SQL、参数等） */
    @Column(name = "step_config", columnDefinition = "JSON")
    @Convert(converter = JsonConverter.class)
    private Map<String, Object> stepConfig;

    /** 依赖的前置步骤名称（逗号分隔） */
    @Column(name = "depends_on", length = 500)
    private String dependsOn;

    /** 关联的场景对象（懒加载） */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scenario_id", insertable = false, updatable = false)
    private Scenario scenario;
}
