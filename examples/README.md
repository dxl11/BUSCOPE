# BUSCOPE 示例场景

## 订单下单完整链路

文件: `order-scenario.yaml`

这是一个完整的下单业务场景示例，展示了 BUSCOPE 的核心能力：

### 场景描述

模拟真实的下单流程，包括：
1. 查询商品信息
2. 创建订单
3. 扣减库存（SQL 直接执行）
4. 支付订单
5. 支付回调
6. 更新订单状态

### 使用方法

1. 通过 API 创建场景：
```bash
curl -X POST http://localhost:8080/api/scenarios \
  -H "Content-Type: application/json" \
  -d '{
    "dslContent": "<YAML内容>"
  }'
```

2. 启动压测执行：
```bash
curl -X POST http://localhost:8080/api/executions \
  -H "Content-Type: application/json" \
  -d '{
    "scenarioId": 1,
    "executionName": "订单压测-20241201"
  }'
```

3. 查询报告：
```bash
curl http://localhost:8080/api/reports/executions/1
```

### 特性展示

- **参数分布**: 使用 range、weighted、normal 分布生成测试参数
- **步骤依赖**: 通过 depends_on 定义步骤执行顺序
- **变量提取**: 从 API 响应中提取变量供后续步骤使用
- **SQL 执行**: 直接执行 SQL 语句进行数据库操作
- **条件执行**: 根据条件决定是否执行步骤
