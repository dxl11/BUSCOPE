package com.buscope.dsl.model;

import lombok.Data;
import java.util.*;

@Data
public class ExecutionPlan {
    private String scenarioName;
    private ScenarioConfig config;
    private Map<String, ParamDefinition> params;
    private List<ExecutionStep> steps;
    private Map<String, List<String>> dependencyGraph; // stepName -> list of dependent step names

    @Data
    public static class ExecutionStep {
        private String name;
        private StepDefinition stepDefinition;
        private List<String> dependencies; // step names this step depends on
        private List<String> dependents; // step names that depend on this step
        private int topologicalOrder;
    }
}
