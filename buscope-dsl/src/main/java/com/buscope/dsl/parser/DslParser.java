package com.buscope.dsl.parser;

import com.buscope.dsl.model.ScenarioDefinition;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;

/**
 * DSL 解析器
 * 
 * <p>负责将 YAML 格式的业务场景定义解析为 ScenarioDefinition 对象。
 * 支持从输入流或字符串内容解析 DSL 配置。</p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class DslParser {

    /** YAML 对象映射器，用于解析 YAML 格式的 DSL 配置 */
    private final ObjectMapper yamlMapper;

    /**
     * 构造函数，初始化 YAML 解析器
     */
    public DslParser() {
        this.yamlMapper = new ObjectMapper(new YAMLFactory());
    }

    /**
     * 从输入流解析 DSL YAML 配置
     * 
     * @param yamlStream YAML 格式的输入流
     * @return 解析后的场景定义对象
     * @throws RuntimeException 如果解析失败则抛出异常
     */
    public ScenarioDefinition parse(InputStream yamlStream) {
        try {
            return yamlMapper.readValue(yamlStream, ScenarioDefinition.class);
        } catch (Exception e) {
            log.error("Failed to parse DSL YAML", e);
            throw new RuntimeException("Failed to parse DSL: " + e.getMessage(), e);
        }
    }

    /**
     * 从字符串内容解析 DSL YAML 配置
     * 
     * @param yamlContent YAML 格式的字符串内容
     * @return 解析后的场景定义对象
     * @throws RuntimeException 如果解析失败则抛出异常
     */
    public ScenarioDefinition parse(String yamlContent) {
        try {
            return yamlMapper.readValue(yamlContent, ScenarioDefinition.class);
        } catch (Exception e) {
            log.error("Failed to parse DSL YAML content", e);
            throw new RuntimeException("Failed to parse DSL: " + e.getMessage(), e);
        }
    }
}
