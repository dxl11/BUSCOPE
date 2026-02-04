package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.time.LocalDateTime;

/**
 * 压测场景实体
 * 
 * <p>对应数据库表 bus_scope_scenario，存储压测场景的定义信息。
 * 场景包含完整的 DSL 配置，用于定义压测的业务流程。</p>
 * 
 * @author BUSCOPE
 */
@Entity
@Table(name = "bus_scope_scenario")
@Data
@EqualsAndHashCode(of = "id")
public class Scenario {

    /** 主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 场景名称 */
    @Column(nullable = false, length = 200)
    private String name;

    /** 场景描述 */
    @Column(columnDefinition = "TEXT")
    private String description;

    /** DSL 配置内容（YAML 格式） */
    @Column(name = "dsl_content", nullable = false, columnDefinition = "TEXT")
    private String dslContent;

    /** 场景状态：草稿/激活/归档 */
    @Column(length = 20)
    @Enumerated(EnumType.STRING)
    private ScenarioStatus status = ScenarioStatus.DRAFT;

    /** 创建时间 */
    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /** 更新时间 */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    /**
     * 持久化前回调：设置创建时间和更新时间
     */
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    /**
     * 更新前回调：更新修改时间
     */
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /**
     * 场景状态枚举
     */
    public enum ScenarioStatus {
        /** 草稿：场景已创建但未激活 */
        DRAFT, 
        /** 激活：场景可用于执行压测 */
        ACTIVE, 
        /** 归档：场景已停用 */
        ARCHIVED
    }
}
