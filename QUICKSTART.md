# BUSCOPE 快速启动指南

## 前置要求

- JDK 17+
- Maven 3.6+
- Docker & Docker Compose（可选，用于数据库）

## 方式一：Docker Compose 一键启动（推荐）

```bash
# 1. 启动所有服务
docker-compose up -d

# 2. 等待服务启动（约30秒）
docker-compose logs -f buscope-api

# 3. 访问 API
curl http://localhost:8080/api/scenarios
```

## 方式二：本地开发模式

### 1. 启动数据库服务

```bash
docker-compose -f docker-compose.dev.yml up -d
```

### 2. 创建数据库

```sql
CREATE DATABASE buscope CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

### 3. 修改配置

编辑 `buscope-api/src/main/resources/application.yml`，确认数据库连接信息。

### 4. 启动应用

```bash
cd buscope-api
mvn spring-boot:run
```

## 使用示例

### 1. 创建压测场景

```bash
curl -X POST http://localhost:8080/api/scenarios \
  -H "Content-Type: application/json" \
  -d '{
    "dslContent": "scenario:\n  name: \"测试场景\"\n  config:\n    concurrency: 10\n    duration: 1m\n  steps:\n    - name: \"测试步骤\"\n      type: api\n      method: GET\n      url: \"http://httpbin.org/get\""
  }'
```

### 2. 启动压测执行

```bash
curl -X POST http://localhost:8080/api/executions \
  -H "Content-Type: application/json" \
  -d '{
    "scenarioId": 1,
    "executionName": "测试执行"
  }'
```

### 3. 等待执行完成，然后查询报告

```bash
curl http://localhost:8080/api/reports/executions/1
```

## API 端点

- `GET /api/scenarios` - 列出所有场景
- `POST /api/scenarios` - 创建场景
- `GET /api/scenarios/{id}` - 获取场景详情
- `POST /api/executions` - 启动压测执行
- `GET /api/executions` - 列出所有执行
- `GET /api/executions/{id}` - 获取执行详情
- `POST /api/executions/{id}/stop` - 停止执行
- `POST /api/executions/{id}/analyze` - 触发分析
- `GET /api/reports/executions/{id}` - 获取性能报告

## 故障排查

### 数据库连接失败

检查 MySQL 是否启动：
```bash
docker-compose ps mysql
```

查看日志：
```bash
docker-compose logs mysql
```

### 应用启动失败

查看应用日志：
```bash
docker-compose logs buscope-api
```

检查端口占用：
```bash
netstat -an | grep 8080
```
