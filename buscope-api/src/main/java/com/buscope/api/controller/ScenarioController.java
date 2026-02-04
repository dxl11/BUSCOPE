package com.buscope.api.controller;

import com.buscope.dsl.builder.ExecutionPlanBuilder;
import com.buscope.dsl.model.ExecutionPlan;
import com.buscope.dsl.model.ScenarioDefinition;
import com.buscope.dsl.parser.DslParser;
import com.buscope.dsl.validator.ScenarioValidator;
import com.buscope.storage.model.Scenario;
import com.buscope.storage.repository.ScenarioRepository;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * 场景管理 Controller
 * 
 * <p>提供压测场景的 CRUD 操作：
 * <ul>
 *   <li>创建场景：解析和验证 DSL，保存场景定义</li>
 *   <li>查询场景：支持按状态筛选</li>
 *   <li>更新场景：修改场景信息或 DSL 内容</li>
 *   <li>删除场景</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@RestController
@RequestMapping("/api/scenarios")
@Slf4j
public class ScenarioController {

    @Autowired
    private ScenarioRepository scenarioRepository;
    
    @Autowired
    private DslParser dslParser;
    
    @Autowired
    private ScenarioValidator scenarioValidator;
    
    @Autowired
    private ExecutionPlanBuilder executionPlanBuilder;

    /**
     * 创建压测场景
     * 
     * <p>流程：
     * <ol>
     *   <li>解析 DSL YAML 内容</li>
     *   <li>验证场景定义的合法性</li>
     *   <li>构建执行计划以验证可执行性</li>
     *   <li>保存场景到数据库</li>
     * </ol></p>
     * 
     * @param request 创建请求，包含 DSL YAML 内容
     * @return 创建的场景信息，或错误信息
     */
    @PostMapping
    public ResponseEntity<?> createScenario(@RequestBody CreateScenarioRequest request) {
        try {
            // 解析 DSL：将 YAML 字符串转换为场景定义对象
            ScenarioDefinition scenarioDef = dslParser.parse(request.getDslContent());
            
            // 验证：检查场景定义的合法性（步骤名称、依赖关系等）
            ScenarioValidator.ValidationResult validation = scenarioValidator.validate(scenarioDef);
            if (!validation.isValid()) {
                return ResponseEntity.badRequest()
                        .body(new ErrorResponse("Validation failed: " + validation.getErrors()));
            }

            // 构建执行计划：验证场景可以正常构建执行计划（检测循环依赖等）
            ExecutionPlan plan = executionPlanBuilder.build(scenarioDef);

            // 保存场景：将验证通过的场景保存到数据库
            Scenario scenario = new Scenario();
            scenario.setName(scenarioDef.getName());
            scenario.setDescription(scenarioDef.getDescription());
            scenario.setDslContent(request.getDslContent());
            scenario.setStatus(Scenario.ScenarioStatus.DRAFT); // 默认状态为草稿

            scenario = scenarioRepository.save(scenario);
            return ResponseEntity.ok(new ScenarioResponse(scenario));
        } catch (Exception e) {
            log.error("Failed to create scenario", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<List<ScenarioResponse>> listScenarios(
            @RequestParam(required = false) String status) {
        List<Scenario> scenarios;
        if (status != null) {
            scenarios = scenarioRepository.findByStatus(
                    Scenario.ScenarioStatus.valueOf(status.toUpperCase()));
        } else {
            scenarios = scenarioRepository.findAll();
        }
        
        List<ScenarioResponse> responses = scenarios.stream()
                .map(ScenarioResponse::new)
                .toList();
        return ResponseEntity.ok(responses);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ScenarioResponse> getScenario(@PathVariable Long id) {
        return scenarioRepository.findById(id)
                .map(ScenarioResponse::new)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateScenario(@PathVariable Long id,
                                          @RequestBody UpdateScenarioRequest request) {
        return scenarioRepository.findById(id)
                .map(scenario -> {
                    if (request.getName() != null) {
                        scenario.setName(request.getName());
                    }
                    if (request.getDescription() != null) {
                        scenario.setDescription(request.getDescription());
                    }
                    if (request.getDslContent() != null) {
                        try {
                            ScenarioDefinition scenarioDef = dslParser.parse(request.getDslContent());
                            ScenarioValidator.ValidationResult validation = scenarioValidator.validate(scenarioDef);
                            if (!validation.isValid()) {
                                return ResponseEntity.badRequest()
                                        .body(new ErrorResponse("Validation failed: " + validation.getErrors()));
                            }
                            scenario.setDslContent(request.getDslContent());
                        } catch (Exception e) {
                            return ResponseEntity.badRequest()
                                    .body(new ErrorResponse("Invalid DSL: " + e.getMessage()));
                        }
                    }
                    if (request.getStatus() != null) {
                        scenario.setStatus(Scenario.ScenarioStatus.valueOf(request.getStatus().toUpperCase()));
                    }
                    scenario = scenarioRepository.save(scenario);
                    return ResponseEntity.ok(new ScenarioResponse(scenario));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteScenario(@PathVariable Long id) {
        if (scenarioRepository.existsById(id)) {
            scenarioRepository.deleteById(id);
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.notFound().build();
    }

    @Data
    public static class CreateScenarioRequest {
        private String dslContent;
    }

    @Data
    public static class UpdateScenarioRequest {
        private String name;
        private String description;
        private String dslContent;
        private String status;
    }

    @Data
    public static class ScenarioResponse {
        private Long id;
        private String name;
        private String description;
        private String status;
        private String createdAt;
        private String updatedAt;

        public ScenarioResponse(Scenario scenario) {
            this.id = scenario.getId();
            this.name = scenario.getName();
            this.description = scenario.getDescription();
            this.status = scenario.getStatus() != null ? scenario.getStatus().name() : null;
            this.createdAt = scenario.getCreatedAt() != null ? scenario.getCreatedAt().toString() : null;
            this.updatedAt = scenario.getUpdatedAt() != null ? scenario.getUpdatedAt().toString() : null;
        }
    }

    @Data
    public static class ErrorResponse {
        private String error;

        public ErrorResponse(String error) {
            this.error = error;
        }
    }
}
