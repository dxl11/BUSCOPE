package com.buscope.engine.generator;

import com.buscope.dsl.model.ParamDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 参数生成器
 * 
 * <p>根据参数定义生成测试参数值，支持多种分布类型：
 * <ul>
 *   <li>RANGE: 范围随机值</li>
 *   <li>WEIGHTED: 加权随机值</li>
 *   <li>NORMAL: 正态分布随机值</li>
 *   <li>FIXED: 固定值</li>
 * </ul></p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class ParamGenerator {

    /**
     * 根据参数定义生成参数值
     * 
     * @param paramDef 参数定义，包含类型和配置信息
     * @return 生成的参数值，类型根据参数定义而定
     */
    public Object generate(ParamDefinition paramDef) {
        if (paramDef == null) {
            return null;
        }

        // 根据参数类型选择相应的生成策略
        switch (paramDef.getType()) {
            case RANGE:
                return generateRange(paramDef);
            case WEIGHTED:
                return generateWeighted(paramDef);
            case NORMAL:
                return generateNormal(paramDef);
            case FIXED:
                // 固定值：从自定义配置中获取
                return paramDef.getCustom() != null ? paramDef.getCustom().get("value") : null;
            default:
                log.warn("Unknown param type: {}, returning null", paramDef.getType());
                return null;
        }
    }

    /**
     * 生成范围随机值
     * 
     * <p>在 [min, max] 范围内生成随机整数</p>
     * 
     * @param paramDef 参数定义，需包含 min 和 max 属性
     * @return 范围内的随机整数值
     */
    private Long generateRange(ParamDefinition paramDef) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        long min = paramDef.getMin() != null ? paramDef.getMin() : 0;
        long max = paramDef.getMax() != null ? paramDef.getMax() : 100;
        return random.nextLong(min, max + 1);
    }

    /**
     * 生成加权随机值
     * 
     * <p>根据权重值列表，按权重概率随机选择一个值</p>
     * 
     * @param paramDef 参数定义，需包含 values 列表（每个值有对应的权重）
     * @return 根据权重随机选择的值
     */
    private Object generateWeighted(ParamDefinition paramDef) {
        if (paramDef.getValues() == null || paramDef.getValues().isEmpty()) {
            return null;
        }

        ThreadLocalRandom random = ThreadLocalRandom.current();
        double rand = random.nextDouble(); // 生成 [0, 1) 的随机数
        double cumulative = 0.0; // 累积权重

        // 遍历权重值列表，找到随机数落在的区间
        for (ParamDefinition.WeightedValue weightedValue : paramDef.getValues()) {
            cumulative += weightedValue.getWeight();
            if (rand <= cumulative) {
                return weightedValue.getValue();
            }
        }

        // 兜底：返回最后一个值（防止浮点数精度问题）
        return paramDef.getValues().get(paramDef.getValues().size() - 1).getValue();
    }

    /**
     * 生成正态分布随机值
     * 
     * <p>使用 Box-Muller 变换生成符合正态分布 N(mean, stddev^2) 的随机数</p>
     * 
     * @param paramDef 参数定义，需包含 mean（均值）和 stddev（标准差）属性
     * @return 符合正态分布的随机浮点数
     */
    private Double generateNormal(ParamDefinition paramDef) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double mean = paramDef.getMean() != null ? paramDef.getMean() : 0.0;
        double stddev = paramDef.getStddev() != null ? paramDef.getStddev() : 1.0;
        
        // Box-Muller 变换：将两个均匀分布的随机数转换为标准正态分布
        double u1 = random.nextDouble();
        double u2 = random.nextDouble();
        double z0 = Math.sqrt(-2.0 * Math.log(u1)) * Math.cos(2.0 * Math.PI * u2);
        
        // 转换为指定均值和标准差的正态分布
        return mean + z0 * stddev;
    }
}
