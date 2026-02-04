package com.buscope.dsl.model;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class StepDefinition {
    private String name;
    private StepType type;
    private String method;
    private String url;
    private Map<String, Object> body;
    private Map<String, String> headers;
    private String datasource;
    private String sql;
    private List<Object> params;
    private Map<String, String> extract;
    private List<ValidationRule> validate;
    private String condition;
    private String waitFor;
    private String timeout;
    private List<String> dependsOn;

    public enum StepType {
        API, SQL, CONDITION, LOOP, WAIT
    }

    @Data
    public static class ValidationRule {
        private String expression;
        private String error;
    }
}
