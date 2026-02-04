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

    /**
     * 执行单个步骤
     * 
     * <p>根据步骤类型（API 或 SQL）调用相应的执行器，处理变量替换和提取：
     * <ol>
     *   <li>替换变量：将 URL、SQL、body 中的 ${variable} 替换为实际值</li>
     *   <li>执行步骤：调用 HTTP 或 SQL 执行器</li>
     *   <li>提取变量：从响应中提取变量供后续步骤使用</li>
     * </ol></p>
     * 
     * @param stepDef 步骤定义
     * @param context 变量上下文（包含已生成的参数和已提取的变量）
     * @param stepResults 已执行步骤的结果（用于条件判断等，当前未使用）
     * @return 步骤执行结果
     */
    private StepExecutionResult executeStep(StepDefinition stepDef, Map<String, Object> context,
                                           Map<String, StepExecutionResult> stepResults) {
        StepExecutionResult result = new StepExecutionResult();
        result.setStepName(stepDef.getName());
        result.setStartTime(System.currentTimeMillis());

        try {
            // 替换变量：将模板中的 ${variable} 替换为上下文中的实际值
            String processedUrl = substituteVariables(stepDef.getUrl(), context);
            String processedSql = substituteVariables(stepDef.getSql(), context);
            Map<String, Object> processedBody = substituteVariablesInMap(stepDef.getBody(), context);
            List<Object> processedParams = substituteVariablesInList(stepDef.getParams(), context);

            switch (stepDef.getType()) {
                case API:
                    // 执行 HTTP 请求
                    HttpRequestExecutor.HttpResponse httpResponse = httpRequestExecutor.execute(
                            stepDef.getMethod(), processedUrl, stepDef.getHeaders(), processedBody);
                    result.setHttpResponse(httpResponse);
                    result.setError(httpResponse.isError());
                    result.setErrorMessage(httpResponse.getErrorMessage());
                    
                    // 从响应中提取变量：根据 extract 规则从 JSON 响应中提取值
                    if (!httpResponse.isError() && httpResponse.getBody() != null) {
                        Map<String, Object> extracted = variableExtractor.extract(stepDef.getExtract(), 
                                httpResponse.getBody());
                        result.setVariables(extracted);
                    }
                    break;

                case SQL:
                    // 执行 SQL 语句
                    SqlRequestExecutor.SqlResponse sqlResponse = sqlRequestExecutor.execute(
                            stepDef.getDatasource(), processedSql, processedParams);
                    result.setSqlResponse(sqlResponse);
                    result.setError(sqlResponse.isError());
                    result.setErrorMessage(sqlResponse.getErrorMessage());
                    
                    // 从 SQL 结果中提取变量：将影响行数和查询结果提取为变量
                    if (!sqlResponse.isError() && sqlResponse.getRows() != null && !sqlResponse.getRows().isEmpty()) {
                        Map<String, Object> extracted = new HashMap<>();
                        extracted.put("affectedRows", sqlResponse.getAffectedRows());
                        // 如果只有一行结果，将整行数据提取为变量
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

    /**
     * 替换字符串模板中的变量
     * 
     * <p>将模板中的 ${variableName} 替换为上下文中的实际值</p>
     * 
     * @param template 包含 ${variable} 的模板字符串
     * @param context 变量上下文
     * @return 替换后的字符串
     */
    private String substituteVariables(String template, Map<String, Object> context) {
        if (template == null) {
            return null;
        }
        String result = template;
        // 遍历上下文，替换所有匹配的变量
        for (Map.Entry<String, Object> entry : context.entrySet()) {
            result = result.replace("${" + entry.getKey() + "}", String.valueOf(entry.getValue()));
        }
        return result;
    }

    /**
     * 替换 Map 中的变量
     * 
     * <p>递归处理 Map 中的字符串值，替换其中的变量引用</p>
     * 
     * @param map 包含变量的 Map
     * @param context 变量上下文
     * @return 替换后的 Map
     */
    private Map<String, Object> substituteVariablesInMap(Map<String, Object> map, Map<String, Object> context) {
        if (map == null) {
            return null;
        }
        Map<String, Object> result = new HashMap<>();
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            Object value = entry.getValue();
            // 如果值是字符串，进行变量替换；否则直接使用原值
            if (value instanceof String) {
                result.put(entry.getKey(), substituteVariables((String) value, context));
            } else {
                result.put(entry.getKey(), value);
            }
        }
        return result;
    }

    /**
     * 替换 List 中的变量
     * 
     * <p>处理 List 中的字符串元素，替换其中的变量引用</p>
     * 
     * @param list 包含变量的 List
     * @param context 变量上下文
     * @return 替换后的 List
     */
    private List<Object> substituteVariablesInList(List<Object> list, Map<String, Object> context) {
        if (list == null) {
            return null;
        }
        return list.stream()
                .map(item -> item instanceof String ? substituteVariables((String) item, context) : item)
                .collect(Collectors.toList());
    }

    /**
     * 场景执行结果
     * 
     * <p>包含整个场景的执行结果，包括所有步骤的执行情况</p>
     */
    public static class ExecutionResult {
        /** 请求 ID（唯一标识一次业务请求） */
        private String requestId;
        /** 场景开始执行时间（毫秒时间戳） */
        private long startTime;
        /** 场景结束执行时间（毫秒时间戳） */
        private long endTime;
        /** 场景总执行耗时（毫秒） */
        private int durationMs;
        /** 是否发生错误 */
        private boolean error;
        /** 错误消息 */
        private String errorMessage;
        /** 每个步骤的执行结果映射：步骤名称 -> 步骤执行结果 */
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

    /**
     * 步骤执行结果
     * 
     * <p>包含单个步骤的执行结果，包括执行时间、响应、提取的变量等</p>
     */
    public static class StepExecutionResult {
        /** 步骤名称 */
        private String stepName;
        /** 步骤开始执行时间（毫秒时间戳） */
        private long startTime;
        /** 步骤结束执行时间（毫秒时间戳） */
        private long endTime;
        /** 步骤执行耗时（毫秒） */
        private int durationMs;
        /** 是否发生错误 */
        private boolean error;
        /** 错误消息 */
        private String errorMessage;
        /** 从步骤响应中提取的变量（供后续步骤使用） */
        private Map<String, Object> variables;
        /** HTTP 响应（API 步骤） */
        private HttpRequestExecutor.HttpResponse httpResponse;
        /** SQL 响应（SQL 步骤） */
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
