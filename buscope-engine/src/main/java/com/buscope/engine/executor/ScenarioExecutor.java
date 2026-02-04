package com.buscope.engine.executor;

import com.buscope.dsl.model.ExecutionPlan;
import com.buscope.dsl.model.ParamDefinition;
import com.buscope.dsl.model.StepDefinition;
import com.buscope.engine.generator.ParamGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 场景执行器
 * 
 * <p>负责执行业务场景的完整流程：
 * <ul>
 *   <li>生成初始测试参数</li>
 *   <li>按拓扑顺序执行步骤（确保依赖步骤先执行）</li>
 *   <li>执行 HTTP 请求和 SQL 语句</li>
 *   <li>从响应中提取变量供后续步骤使用</li>
 *   <li>处理步骤依赖关系和错误情况</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class ScenarioExecutor {

    @Autowired
    private ParamGenerator paramGenerator;
    
    @Autowired
    private HttpRequestExecutor httpRequestExecutor;
    
    @Autowired
    private SqlRequestExecutor sqlRequestExecutor;
    
    @Autowired
    private VariableExtractor variableExtractor;

    /**
     * 执行场景
     * 
     * <p>按照执行计划的拓扑顺序执行所有步骤，处理变量传递和依赖关系</p>
     * 
     * @param plan 执行计划，包含步骤定义和执行顺序
     * @param requestId 请求 ID，用于关联指标
     * @return 执行结果，包含每个步骤的执行情况和总体结果
     */
    public ExecutionResult execute(ExecutionPlan plan, String requestId) {
        ExecutionResult result = new ExecutionResult();
        result.setRequestId(requestId);
        result.setStartTime(System.currentTimeMillis());

        // 生成初始参数：根据参数定义生成测试数据
        Map<String, Object> context = generateInitialParams(plan.getParams());
        context.put("requestId", requestId);

        // 按拓扑顺序执行步骤（确保依赖的步骤先执行）
        Map<String, StepExecutionResult> stepResults = new ConcurrentHashMap<>();
        
        try {
            for (ExecutionPlan.ExecutionStep step : plan.getSteps()) {
                // 检查依赖：确保所有依赖的步骤都已成功执行
                if (!areDependenciesSatisfied(step, stepResults)) {
                    result.setError(true);
                    result.setErrorMessage("Dependencies not satisfied for step: " + step.getName());
                    break;
                }

                // 执行步骤：调用相应的执行器（HTTP 或 SQL）
                StepExecutionResult stepResult = executeStep(step.getStepDefinition(), context, stepResults);
                stepResults.put(step.getName(), stepResult);

                // 提取变量：从步骤响应中提取变量，供后续步骤使用
                if (stepResult.getVariables() != null) {
                    context.putAll(stepResult.getVariables());
                }

                // 如果步骤执行失败，停止整个场景的执行
                if (stepResult.isError()) {
                    result.setError(true);
                    result.setErrorMessage("Step failed: " + step.getName() + " - " + stepResult.getErrorMessage());
                    break;
                }
            }
        } catch (Exception e) {
            log.error("Scenario execution failed", e);
            result.setError(true);
            result.setErrorMessage(e.getMessage());
        } finally {
            result.setEndTime(System.currentTimeMillis());
            result.setDurationMs((int) (result.getEndTime() - result.getStartTime()));
            result.setStepResults(stepResults);
        }

        return result;
    }

    /**
     * 生成初始参数
     * 
     * <p>根据参数定义生成初始测试参数值</p>
     * 
     * @param paramDefs 参数定义映射：参数名 -> 参数定义
     * @return 生成的参数映射：参数名 -> 参数值
     */
    private Map<String, Object> generateInitialParams(Map<String, ParamDefinition> paramDefs) {
        Map<String, Object> params = new HashMap<>();
        if (paramDefs != null) {
            for (Map.Entry<String, ParamDefinition> entry : paramDefs.entrySet()) {
                params.put(entry.getKey(), paramGenerator.generate(entry.getValue()));
            }
        }
        return params;
    }

    /**
     * 检查步骤的依赖是否已满足
     * 
     * <p>确保所有依赖的步骤都已成功执行</p>
     * 
     * @param step 当前步骤
     * @param stepResults 已执行步骤的结果映射
     * @return 如果所有依赖都已满足返回 true，否则返回 false
     */
    private boolean areDependenciesSatisfied(ExecutionPlan.ExecutionStep step, 
                                            Map<String, StepExecutionResult> stepResults) {
        if (step.getDependencies() == null || step.getDependencies().isEmpty()) {
            return true; // 无依赖，可以直接执行
        }

        // 检查每个依赖步骤是否已成功执行
        for (String dep : step.getDependencies()) {
            StepExecutionResult depResult = stepResults.get(dep);
            if (depResult == null || depResult.isError()) {
                return false; // 依赖步骤未执行或执行失败
            }
        }
        return true;
    }

    private StepExecutionResult executeStep(StepDefinition stepDef, Map<String, Object> context,
                                           Map<String, StepExecutionResult> stepResults) {
        StepExecutionResult result = new StepExecutionResult();
        result.setStepName(stepDef.getName());
        result.setStartTime(System.currentTimeMillis());

        try {
            // Substitute variables in URL, SQL, body, etc.
            String processedUrl = substituteVariables(stepDef.getUrl(), context);
            String processedSql = substituteVariables(stepDef.getSql(), context);
            Map<String, Object> processedBody = substituteVariablesInMap(stepDef.getBody(), context);
            List<Object> processedParams = substituteVariablesInList(stepDef.getParams(), context);

            switch (stepDef.getType()) {
                case API:
                    HttpRequestExecutor.HttpResponse httpResponse = httpRequestExecutor.execute(
                            stepDef.getMethod(), processedUrl, stepDef.getHeaders(), processedBody);
                    result.setHttpResponse(httpResponse);
                    result.setError(httpResponse.isError());
                    result.setErrorMessage(httpResponse.getErrorMessage());
                    
                    // Extract variables
                    if (!httpResponse.isError() && httpResponse.getBody() != null) {
                        Map<String, Object> extracted = variableExtractor.extract(stepDef.getExtract(), 
                                httpResponse.getBody());
                        result.setVariables(extracted);
                    }
                    break;

                case SQL:
                    SqlRequestExecutor.SqlResponse sqlResponse = sqlRequestExecutor.execute(
                            stepDef.getDatasource(), processedSql, processedParams);
                    result.setSqlResponse(sqlResponse);
                    result.setError(sqlResponse.isError());
                    result.setErrorMessage(sqlResponse.getErrorMessage());
                    
                    // Extract variables from SQL result (if needed)
                    if (!sqlResponse.isError() && sqlResponse.getRows() != null && !sqlResponse.getRows().isEmpty()) {
                        Map<String, Object> extracted = new HashMap<>();
                        extracted.put("affectedRows", sqlResponse.getAffectedRows());
                        if (sqlResponse.getRows().size() == 1) {
                            extracted.putAll(sqlResponse.getRows().get(0));
                        }
                        result.setVariables(extracted);
                    }
                    break;

                default:
                    result.setError(true);
                    result.setErrorMessage("Unsupported step type: " + stepDef.getType());
            }
        } catch (Exception e) {
            log.error("Step execution failed: " + stepDef.getName(), e);
            result.setError(true);
            result.setErrorMessage(e.getMessage());
        } finally {
            result.setEndTime(System.currentTimeMillis());
            result.setDurationMs((int) (result.getEndTime() - result.getStartTime()));
        }

        return result;
    }

    private String substituteVariables(String template, Map<String, Object> context) {
        if (template == null) {
            return null;
        }
        String result = template;
        for (Map.Entry<String, Object> entry : context.entrySet()) {
            result = result.replace("${" + entry.getKey() + "}", String.valueOf(entry.getValue()));
        }
        return result;
    }

    private Map<String, Object> substituteVariablesInMap(Map<String, Object> map, Map<String, Object> context) {
        if (map == null) {
            return null;
        }
        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            Object value = entry.getValue();
            if (value instanceof String) {
                result.put(entry.getKey(), substituteVariables((String) value, context));
            } else {
                result.put(entry.getKey(), value);
            }
        }
        return result;
    }

    private List<Object> substituteVariablesInList(List<Object> list, Map<String, Object> context) {
        if (list == null) {
            return null;
        }
        return list.stream()
                .map(item -> item instanceof String ? substituteVariables((String) item, context) : item)
                .collect(Collectors.toList());
    }

    public static class ExecutionResult {
        private String requestId;
        private long startTime;
        private long endTime;
        private int durationMs;
        private boolean error;
        private String errorMessage;
        private Map<String, StepExecutionResult> stepResults = new HashMap<>();

        // Getters and setters
        public String getRequestId() { return requestId; }
        public void setRequestId(String requestId) { this.requestId = requestId; }
        
        public long getStartTime() { return startTime; }
        public void setStartTime(long startTime) { this.startTime = startTime; }
        
        public long getEndTime() { return endTime; }
        public void setEndTime(long endTime) { this.endTime = endTime; }
        
        public int getDurationMs() { return durationMs; }
        public void setDurationMs(int durationMs) { this.durationMs = durationMs; }
        
        public boolean isError() { return error; }
        public void setError(boolean error) { this.error = error; }
        
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
        
        public Map<String, StepExecutionResult> getStepResults() { return stepResults; }
        public void setStepResults(Map<String, StepExecutionResult> stepResults) { this.stepResults = stepResults; }
    }

    public static class StepExecutionResult {
        private String stepName;
        private long startTime;
        private long endTime;
        private int durationMs;
        private boolean error;
        private String errorMessage;
        private Map<String, Object> variables;
        private HttpRequestExecutor.HttpResponse httpResponse;
        private SqlRequestExecutor.SqlResponse sqlResponse;

        // Getters and setters
        public String getStepName() { return stepName; }
        public void setStepName(String stepName) { this.stepName = stepName; }
        
        public long getStartTime() { return startTime; }
        public void setStartTime(long startTime) { this.startTime = startTime; }
        
        public long getEndTime() { return endTime; }
        public void setEndTime(long endTime) { this.endTime = endTime; }
        
        public int getDurationMs() { return durationMs; }
        public void setDurationMs(int durationMs) { this.durationMs = durationMs; }
        
        public boolean isError() { return error; }
        public void setError(boolean error) { this.error = error; }
        
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
        
        public Map<String, Object> getVariables() { return variables; }
        public void setVariables(Map<String, Object> variables) { this.variables = variables; }
        
        public HttpRequestExecutor.HttpResponse getHttpResponse() { return httpResponse; }
        public void setHttpResponse(HttpRequestExecutor.HttpResponse httpResponse) { this.httpResponse = httpResponse; }
        
        public SqlRequestExecutor.SqlResponse getSqlResponse() { return sqlResponse; }
        public void setSqlResponse(SqlRequestExecutor.SqlResponse sqlResponse) { this.sqlResponse = sqlResponse; }
    }
}
