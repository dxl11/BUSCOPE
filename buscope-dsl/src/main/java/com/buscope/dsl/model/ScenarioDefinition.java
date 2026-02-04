package com.buscope.dsl.model;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class ScenarioDefinition {
    private String name;
    private String description;
    private ScenarioConfig config;
    private Map<String, ParamDefinition> params;
    private List<StepDefinition> steps;
    private List<TrafficMix> trafficMix;
}
