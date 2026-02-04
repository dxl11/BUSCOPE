package com.buscope.dsl.validator;

import com.buscope.dsl.model.ScenarioDefinition;
import com.buscope.dsl.model.StepDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 场景验证器
 * 
 * <p>负责验证业务场景定义的合法性，包括：
 * <ul>
 *   <li>场景名称和步骤名称的必填性</li>
 *   <li>步骤名称的唯一性</li>
 *   <li>步骤依赖关系的有效性</li>
 *   <li>循环依赖检测</li>
 *   <li>步骤类型特定的必填字段验证</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class ScenarioValidator {

    /**
     * 验证场景定义的合法性
     * 
     * @param scenario 待验证的场景定义
     * @return 验证结果，包含错误和警告信息
     */
    public ValidationResult validate(ScenarioDefinition scenario) {
        ValidationResult result = new ValidationResult();
        
        // 基础校验：场景定义不能为空
        if (scenario == null) {
            result.addError("Scenario definition is null");
            return result;
        }

        // 场景名称必填
        if (scenario.getName() == null || scenario.getName().trim().isEmpty()) {
            result.addError("Scenario name is required");
        }

        // 至少需要一个步骤
        if (scenario.getSteps() == null || scenario.getSteps().isEmpty()) {
            result.addError("Scenario must have at least one step");
            return result;
        }

        // 验证步骤名称的唯一性
        Set<String> stepNames = new HashSet<>();
        for (StepDefinition step : scenario.getSteps()) {
            if (step.getName() == null || step.getName().trim().isEmpty()) {
                result.addError("Step name is required");
            } else if (stepNames.contains(step.getName())) {
                result.addError("Duplicate step name: " + step.getName());
            } else {
                stepNames.add(step.getName());
            }
        }

        // 验证依赖关系：确保依赖的步骤存在
        Set<String> allStepNames = new HashSet<>(stepNames);
        for (StepDefinition step : scenario.getSteps()) {
            if (step.getDependsOn() != null) {
                for (String dep : step.getDependsOn()) {
                    if (!allStepNames.contains(dep)) {
                        result.addError("Step '" + step.getName() + "' depends on non-existent step: " + dep);
                    }
                }
            }
        }

        // 检测循环依赖
        if (hasCircularDependency(scenario)) {
            result.addError("Circular dependency detected in step definitions");
        }

        // 验证每个步骤的类型特定要求
        for (StepDefinition step : scenario.getSteps()) {
            validateStep(step, result);
        }

        return result;
    }

    /**
     * 验证单个步骤的合法性
     * 
     * @param step 待验证的步骤定义
     * @param result 验证结果对象，用于收集错误信息
     */
    private void validateStep(StepDefinition step, ValidationResult result) {
        if (step.getType() == null) {
            result.addError("Step type is required for step: " + step.getName());
            return;
        }

        // 根据步骤类型验证必填字段
        switch (step.getType()) {
            case API:
                // API 步骤必须包含 URL 和 HTTP 方法
                if (step.getUrl() == null || step.getUrl().trim().isEmpty()) {
                    result.addError("API step '" + step.getName() + "' must have a URL");
                }
                if (step.getMethod() == null || step.getMethod().trim().isEmpty()) {
                    result.addError("API step '" + step.getName() + "' must have a method");
                }
                break;
            case SQL:
                // SQL 步骤必须包含 SQL 语句和数据源名称
                if (step.getSql() == null || step.getSql().trim().isEmpty()) {
                    result.addError("SQL step '" + step.getName() + "' must have SQL statement");
                }
                if (step.getDatasource() == null || step.getDatasource().trim().isEmpty()) {
                    result.addError("SQL step '" + step.getName() + "' must have datasource");
                }
                break;
        }
    }

    /**
     * 检测场景定义中是否存在循环依赖
     * 
     * <p>使用深度优先搜索（DFS）算法检测依赖图中的环</p>
     * 
     * @param scenario 场景定义
     * @return 如果存在循环依赖返回 true，否则返回 false
     */
    private boolean hasCircularDependency(ScenarioDefinition scenario) {
        Map<String, List<String>> graph = new HashMap<>();
        Map<String, Integer> visited = new HashMap<>();
        
        // 构建依赖图：步骤名称 -> 依赖的步骤名称列表
        for (StepDefinition step : scenario.getSteps()) {
            String stepName = step.getName();
            graph.put(stepName, step.getDependsOn() != null ? step.getDependsOn() : new ArrayList<>());
            visited.put(stepName, 0); // 0: 未访问, 1: 已访问
        }

        // 对每个未访问的节点进行 DFS，检测是否存在环
        for (String stepName : graph.keySet()) {
            if (visited.get(stepName) == 0) {
                if (hasCycle(graph, stepName, visited, new HashSet<>())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 使用 DFS 检测从指定节点开始的路径中是否存在环
     * 
     * @param graph 依赖图
     * @param node 当前节点
     * @param visited 访问状态映射（0: 未访问, 1: 已访问）
     * @param recursionStack 递归栈，用于检测回边（back edge）
     * @return 如果检测到环返回 true
     */
    private boolean hasCycle(Map<String, List<String>> graph, String node, 
                            Map<String, Integer> visited, Set<String> recursionStack) {
        visited.put(node, 1); // 标记为已访问
        recursionStack.add(node); // 加入递归栈

        // 遍历所有依赖节点
        for (String neighbor : graph.getOrDefault(node, new ArrayList<>())) {
            // 如果邻居节点未访问，递归检测
            if (visited.get(neighbor) == 0 && hasCycle(graph, neighbor, visited, recursionStack)) {
                return true;
            } 
            // 如果邻居节点在递归栈中，说明存在回边，检测到环
            else if (recursionStack.contains(neighbor)) {
                return true;
            }
        }

        // 回溯：从递归栈中移除当前节点
        recursionStack.remove(node);
        return false;
    }

    /**
     * 验证结果类
     * 
     * <p>包含验证过程中收集的错误和警告信息</p>
     */
    public static class ValidationResult {
        /** 错误信息列表 */
        private List<String> errors = new ArrayList<>();
        /** 警告信息列表 */
        private List<String> warnings = new ArrayList<>();

        /**
         * 添加错误信息
         * 
         * @param error 错误描述
         */
        public void addError(String error) {
            errors.add(error);
        }

        /**
         * 添加警告信息
         * 
         * @param warning 警告描述
         */
        public void addWarning(String warning) {
            warnings.add(warning);
        }

        /**
         * 判断验证是否通过
         * 
         * @return 如果没有错误返回 true，否则返回 false
         */
        public boolean isValid() {
            return errors.isEmpty();
        }

        /**
         * 获取所有错误信息
         * 
         * @return 错误信息列表
         */
        public List<String> getErrors() {
            return errors;
        }

        /**
         * 获取所有警告信息
         * 
         * @return 警告信息列表
         */
        public List<String> getWarnings() {
            return warnings;
        }
    }
}
