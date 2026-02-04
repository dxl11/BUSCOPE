package com.buscope.dsl.model;

import lombok.Data;

@Data
public class ScenarioConfig {
    private Integer concurrency = 10;
    private String rampUp = "10s";
    private String duration = "1m";
    private String thinkTime = "0s";
}
