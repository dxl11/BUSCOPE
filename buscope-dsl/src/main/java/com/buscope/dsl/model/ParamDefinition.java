package com.buscope.dsl.model;

import lombok.Data;
import java.util.List;
import java.util.Map;

@Data
public class ParamDefinition {
    private ParamType type;
    private Long min;
    private Long max;
    private Double mean;
    private Double stddev;
    private List<WeightedValue> values;
    private Map<String, Object> custom;

    public enum ParamType {
        RANGE, WEIGHTED, NORMAL, FIXED, CUSTOM
    }

    @Data
    public static class WeightedValue {
        private Object value;
        private Double weight;
    }
}
