package com.buscope.storage.model;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.persistence.AttributeConverter;
import javax.persistence.Converter;
import java.util.Map;

/**
 * JSON 转换器
 * 
 * <p>JPA 属性转换器，用于在数据库 JSON 字段和 Java Map 对象之间转换。
 * 支持将 Map<String, Object> 序列化为 JSON 字符串存储到数据库，
 * 以及将 JSON 字符串反序列化为 Map 对象。</p>
 * 
 * @author BUSCOPE
 */
@Converter
public class JsonConverter implements AttributeConverter<Map<String, Object>, String> {

    /** JSON 对象映射器，用于序列化和反序列化 */
    private static final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 将 Map 转换为数据库存储的 JSON 字符串
     * 
     * @param attribute Map 对象
     * @return JSON 字符串
     */
    @Override
    public String convertToDatabaseColumn(Map<String, Object> attribute) {
        if (attribute == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(attribute);
        } catch (Exception e) {
            throw new RuntimeException("Error converting map to JSON", e);
        }
    }

    /**
     * 将数据库的 JSON 字符串转换为 Map 对象
     * 
     * @param dbData JSON 字符串
     * @return Map 对象
     */
    @Override
    public Map<String, Object> convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.readValue(dbData, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            throw new RuntimeException("Error converting JSON to map", e);
        }
    }
}
