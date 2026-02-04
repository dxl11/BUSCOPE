package com.buscope.api.controller;

import com.buscope.collector.api.ApiMetricsCollector;
import com.buscope.collector.correlation.MetricCorrelationEngine;
import com.buscope.collector.sql.SqlInterceptor;
import com.buscope.collector.system.SystemMetricsCollector;
import com.buscope.dsl.builder.ExecutionPlanBuilder;
import com.buscope.dsl.model.ExecutionPlan;
import com.buscope.dsl.model.ScenarioDefinition;
import com.buscope.dsl.parser.DslParser;
import com.buscope.engine.generator.LoadGenerator;
import com.buscope.storage.model.Execution;
import com.buscope.storage.model.Scenario;
import com.buscope.storage.repository.ExecutionRepository;
import com.buscope.storage.repository.ScenarioRepository;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/executions")
@Slf4j
public class ExecutionController {

    @Autowired
    private ExecutionRepository executionRepository;
    
    @Autowired
    private ScenarioRepository scenarioRepository;
    
    @Autowired
    private DslParser dslParser;
    
    @Autowired
    private ExecutionPlanBuilder executionPlanBuilder;
    
    @Autowired
    private LoadGenerator loadGenerator;
    
    @Autowired
    private ApiMetricsCollector apiMetricsCollector;
    
    @Autowired
    private SystemMetricsCollector systemMetricsCollector;
    
    @Autowired
    private MetricCorrelationEngine correlationEngine;

    @PostMapping
    public ResponseEntity<?> startExecution(@RequestBody StartExecutionRequest request) {
        try {
            Scenario scenario = scenarioRepository.findById(request.getScenarioId())
                    .orElseThrow(() -> new RuntimeException("Scenario not found"));

            // Parse DSL and build execution plan
            ScenarioDefinition scenarioDef = dslParser.parse(scenario.getDslContent());
            ExecutionPlan plan = executionPlanBuilder.build(scenarioDef);

            // Create execution record
            Execution execution = new Execution();
            execution.setScenarioId(request.getScenarioId());
            execution.setExecutionName(request.getExecutionName() != null ? 
                    request.getExecutionName() : "Execution " + UUID.randomUUID().toString().substring(0, 8));
            execution.setStartTime(LocalDateTime.now());
            execution.setStatus(Execution.ExecutionStatus.RUNNING);
            execution = executionRepository.save(execution);

            // Start system metrics collection
            systemMetricsCollector.startCollecting(execution.getId(), 5);

            // Start load test
            LoadGenerator.LoadExecution loadExecution = loadGenerator.startLoadTest(plan, execution.getId());

            return ResponseEntity.ok(new ExecutionResponse(execution));
        } catch (Exception e) {
            log.error("Failed to start execution", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<List<ExecutionResponse>> listExecutions(
            @RequestParam(required = false) Long scenarioId) {
        List<Execution> executions;
        if (scenarioId != null) {
            executions = executionRepository.findByScenarioId(scenarioId);
        } else {
            executions = executionRepository.findAll();
        }
        
        List<ExecutionResponse> responses = executions.stream()
                .map(ExecutionResponse::new)
                .toList();
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExecutionResponse> getExecution(@PathVariable Long id) {
        return executionRepository.findById(id)
                .map(ExecutionResponse::new)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/stop")
    public ResponseEntity<?> stopExecution(@PathVariable Long id) {
        return executionRepository.findById(id)
                .map(execution -> {
                    loadGenerator.stopLoadTest(id);
                    execution.setStatus(Execution.ExecutionStatus.CANCELLED);
                    execution.setEndTime(LocalDateTime.now());
                    executionRepository.save(execution);
                    return ResponseEntity.ok(new ExecutionResponse(execution));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/analyze")
    public ResponseEntity<?> analyzeExecution(@PathVariable Long id) {
        try {
            Execution execution = executionRepository.findById(id)
                    .orElseThrow(() -> new RuntimeException("Execution not found"));

            // Mark as completed if still running
            if (execution.getStatus() == Execution.ExecutionStatus.RUNNING) {
                execution.setStatus(Execution.ExecutionStatus.COMPLETED);
                execution.setEndTime(LocalDateTime.now());
                executionRepository.save(execution);
            }

            // Run correlation
            correlationEngine.correlateExecution(id);

            return ResponseEntity.ok(new MessageResponse("Analysis completed"));
        } catch (Exception e) {
            log.error("Failed to analyze execution", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    @Data
    public static class StartExecutionRequest {
        private Long scenarioId;
        private String executionName;
    }

    @Data
    public static class ExecutionResponse {
        private Long id;
        private Long scenarioId;
        private String executionName;
        private String startTime;
        private String endTime;
        private String status;

        public ExecutionResponse(Execution execution) {
            this.id = execution.getId();
            this.scenarioId = execution.getScenarioId();
            this.executionName = execution.getExecutionName();
            this.startTime = execution.getStartTime() != null ? execution.getStartTime().toString() : null;
            this.endTime = execution.getEndTime() != null ? execution.getEndTime().toString() : null;
            this.status = execution.getStatus() != null ? execution.getStatus().name() : null;
        }
    }

    @Data
    public static class ErrorResponse {
        private String error;

        public ErrorResponse(String error) {
            this.error = error;
        }
    }

    @Data
    public static class MessageResponse {
        private String message;

        public MessageResponse(String message) {
            this.message = message;
        }
    }
}
