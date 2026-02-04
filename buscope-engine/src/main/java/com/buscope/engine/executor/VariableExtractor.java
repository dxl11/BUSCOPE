package com.buscope.engine.executor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 变量提取器
 * 
 * <p>从 HTTP 响应 JSON 中提取变量值，供后续步骤使用。
 * 支持简单的 JSONPath 语法（如 $.data.orderId）。</p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class VariableExtractor {

    /** JSON 对象映射器，用于解析 JSON 响应 */
    private final ObjectMapper objectMapper;

    /**
     * 构造函数，初始化 JSON 解析器
     */
    public VariableExtractor() {
        this.objectMapper = new ObjectMapper();
    }

    /**
     * 从响应体中提取变量
     * 
     * <p>根据提取规则（变量名 -> JSONPath），从响应 JSON 中提取对应的值</p>
     * 
     * @param extractRules 提取规则映射：变量名 -> JSONPath（如 "orderId" -> "$.data.orderId"）
     * @param responseBody HTTP 响应的 JSON 字符串
     * @return 提取的变量映射：变量名 -> 变量值
     */
    public Map<String, Object> extract(Map<String, String> extractRules, String responseBody) {
        Map<String, Object> variables = new HashMap<>();
        
        // 参数校验
        if (extractRules == null || extractRules.isEmpty() || responseBody == null) {
            return variables;
        }

        try {
            // 解析 JSON 响应
            JsonNode rootNode = objectMapper.readTree(responseBody);
            
            // 遍历每个提取规则
            for (Map.Entry<String, String> rule : extractRules.entrySet()) {
                String varName = rule.getKey();
                String jsonPath = rule.getValue();
                
                // 根据 JSONPath 提取值
                Object value = extractValue(rootNode, jsonPath);
                if (value != null) {
                    variables.put(varName, value);
                }
            }
        } catch (Exception e) {
            log.warn("Failed to extract variables from response", e);
        }

        return variables;
    }

    /**
     * 根据 JSONPath 从 JSON 节点中提取值
     * 
     * <p>支持简单的 JSONPath 语法：
     * <ul>
     *   <li>$.key - 提取根节点的 key 字段</li>
     *   <li>$.key.subkey - 提取嵌套字段</li>
     * </ul></p>
     * 
     * @param node JSON 根节点
     * @param jsonPath JSONPath 表达式（如 "$.data.orderId"）
     * @return 提取的值，类型根据 JSON 节点类型自动转换
     */
    private Object extractValue(JsonNode node, String jsonPath) {
        if (jsonPath == null || jsonPath.isEmpty()) {
            return null;
        }

        // 简单的 JSONPath 实现（支持 $.key 和 $.key.subkey）
        if (jsonPath.startsWith("$.")) {
            String path = jsonPath.substring(2); // 去掉 "$."
            String[] parts = path.split("\\."); // 按 "." 分割路径
            
            // 逐级访问 JSON 节点
            JsonNode current = node;
            for (String part : parts) {
                if (current == null) {
                    return null; // 路径不存在
                }
                current = current.get(part);
            }
            
            // 根据节点类型转换为对应的 Java 类型
            if (current != null) {
                if (current.isTextual()) {
                    return current.asText(); // 字符串
                } else if (current.isNumber()) {
                    // 数字类型：优先返回整数，否则返回长整数或浮点数
                    if (current.isInt()) {
                        return current.asInt();
                    } else if (current.isLong()) {
                        return current.asLong();
                    } else {
                        return current.asDouble();
                    }
                } else if (current.isBoolean()) {
                    return current.asBoolean(); // 布尔值
                } else {
                    return current.toString(); // 其他类型转为字符串
                }
            }
        }
        
        return null;
    }
}
