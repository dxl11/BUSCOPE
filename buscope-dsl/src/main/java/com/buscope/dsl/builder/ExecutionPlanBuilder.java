package com.buscope.dsl.builder;

import com.buscope.dsl.model.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 执行计划构建器
 * 
 * <p>负责将场景定义转换为可执行的执行计划，包括：
 * <ul>
 *   <li>构建步骤依赖图</li>
 *   <li>使用拓扑排序确定执行顺序</li>
 *   <li>建立步骤之间的依赖和被依赖关系</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class ExecutionPlanBuilder {

    /**
     * 构建执行计划
     * 
     * <p>将场景定义转换为包含执行顺序和依赖关系的执行计划</p>
     * 
     * @param scenario 场景定义
     * @return 执行计划对象
     * @throws RuntimeException 如果检测到循环依赖或缺失步骤
     */
    public ExecutionPlan build(ScenarioDefinition scenario) {
        ExecutionPlan plan = new ExecutionPlan();
        plan.setScenarioName(scenario.getName());
        plan.setConfig(scenario.getConfig());
        plan.setParams(scenario.getParams());

        // 构建依赖图：步骤名称 -> 依赖的步骤名称列表
        Map<String, List<String>> dependencyGraph = buildDependencyGraph(scenario.getSteps());
        plan.setDependencyGraph(dependencyGraph);

        // 使用拓扑排序确定执行顺序（确保依赖的步骤先执行）
        List<String> topologicalOrder = topologicalSort(scenario.getSteps(), dependencyGraph);

        // 构建执行步骤对象
        Map<String, ExecutionPlan.ExecutionStep> stepMap = new HashMap<>();
        List<ExecutionPlan.ExecutionStep> executionSteps = new ArrayList<>();

        for (int i = 0; i < scenario.getSteps().size(); i++) {
            StepDefinition stepDef = scenario.getSteps().get(i);
            String stepName = stepDef.getName();
            
            ExecutionPlan.ExecutionStep execStep = new ExecutionPlan.ExecutionStep();
            execStep.setName(stepName);
            execStep.setStepDefinition(stepDef);
            execStep.setDependencies(stepDef.getDependsOn() != null ? 
                    new ArrayList<>(stepDef.getDependsOn()) : new ArrayList<>());
            execStep.setTopologicalOrder(topologicalOrder.indexOf(stepName));
            
            stepMap.put(stepName, execStep);
        }

        // 设置被依赖关系（反向关系）
        for (ExecutionPlan.ExecutionStep step : stepMap.values()) {
            List<String> dependents = new ArrayList<>();
            for (Map.Entry<String, ExecutionPlan.ExecutionStep> entry : stepMap.entrySet()) {
                if (entry.getValue().getDependencies().contains(step.getName())) {
                    dependents.add(entry.getKey());
                }
            }
            step.setDependents(dependents);
        }

        // 按拓扑顺序排序步骤
        executionSteps.addAll(stepMap.values());
        executionSteps.sort(Comparator.comparingInt(ExecutionPlan.ExecutionStep::getTopologicalOrder));
        plan.setSteps(executionSteps);

        return plan;
    }

    /**
     * 构建依赖图
     * 
     * @param steps 步骤定义列表
     * @return 依赖图映射：步骤名称 -> 依赖的步骤名称列表
     */
    private Map<String, List<String>> buildDependencyGraph(List<StepDefinition> steps) {
        Map<String, List<String>> graph = new HashMap<>();
        for (StepDefinition step : steps) {
            graph.put(step.getName(), step.getDependsOn() != null ? 
                    new ArrayList<>(step.getDependsOn()) : new ArrayList<>());
        }
        return graph;
    }

    /**
     * 拓扑排序
     * 
     * <p>使用 Kahn 算法对步骤进行拓扑排序，确保依赖的步骤先于被依赖的步骤执行。
     * 如果存在循环依赖，将抛出异常。</p>
     * 
     * @param steps 步骤定义列表
     * @param dependencyGraph 依赖图
     * @return 拓扑排序后的步骤名称列表
     * @throws RuntimeException 如果检测到循环依赖或步骤缺失
     */
    private List<String> topologicalSort(List<StepDefinition> steps, Map<String, List<String>> dependencyGraph) {
        Map<String, Integer> inDegree = new HashMap<>(); // 入度：每个步骤依赖的步骤数量
        Map<String, List<String>> reverseGraph = new HashMap<>(); // 反向图：步骤 -> 依赖它的步骤列表

        // 初始化：所有步骤的入度为 0
        for (StepDefinition step : steps) {
            String stepName = step.getName();
            inDegree.put(stepName, 0);
            reverseGraph.put(stepName, new ArrayList<>());
        }

        // 构建反向图并计算入度
        for (Map.Entry<String, List<String>> entry : dependencyGraph.entrySet()) {
            String stepName = entry.getKey();
            for (String dep : entry.getValue()) {
                inDegree.put(stepName, inDegree.get(stepName) + 1); // 增加入度
                reverseGraph.get(dep).add(stepName); // 添加到反向图
            }
        }

        // Kahn 算法：从入度为 0 的节点开始
        Queue<String> queue = new LinkedList<>();
        for (Map.Entry<String, Integer> entry : inDegree.entrySet()) {
            if (entry.getValue() == 0) {
                queue.offer(entry.getKey()); // 入度为 0 的步骤可以立即执行
            }
        }

        List<String> result = new ArrayList<>();
        while (!queue.isEmpty()) {
            String current = queue.poll();
            result.add(current);

            // 处理依赖当前步骤的所有步骤
            for (String neighbor : reverseGraph.get(current)) {
                inDegree.put(neighbor, inDegree.get(neighbor) - 1); // 减少入度
                if (inDegree.get(neighbor) == 0) {
                    queue.offer(neighbor); // 入度变为 0，可以执行
                }
            }
        }

        // 如果结果数量不等于步骤数量，说明存在循环依赖或缺失步骤
        if (result.size() != steps.size()) {
            throw new RuntimeException("Circular dependency detected or missing steps");
        }

        return result;
    }
}
