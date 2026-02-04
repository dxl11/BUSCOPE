package com.buscope.storage.model;

import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.persistence.*;
import java.util.Map;

@Entity
@Table(name = "bus_scope_scenario_step")
@Data
@EqualsAndHashCode(of = "id")
public class ScenarioStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "scenario_id", nullable = false)
    private Long scenarioId;

    @Column(name = "step_order", nullable = false)
    private Integer stepOrder;

    @Column(name = "step_type", nullable = false, length = 50)
    private String stepType;

    @Column(name = "step_config", columnDefinition = "JSON")
    @Convert(converter = JsonConverter.class)
    private Map<String, Object> stepConfig;

    @Column(name = "depends_on", length = 500)
    private String dependsOn;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scenario_id", insertable = false, updatable = false)
    private Scenario scenario;
}
