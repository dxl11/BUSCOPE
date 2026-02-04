# BUSCOPE - 业务感知型 SQL/API 压测与性能剖析工具

## 项目简介

BUSCOPE 是一个业务感知型的 SQL/API 压测与性能剖析工具，专为有真实线上系统、复杂业务链路、高并发场景的工程团队设计。

## 核心特性

1. **业务感知压测**：支持业务场景建模，而不是单接口压测
2. **SQL 级别剖析**：自动采集 SQL 执行耗时、慢 SQL、扫描行数等
3. **接口性能与系统指标联动**：关联采集 CPU、内存、GC、线程池等指标
4. **智能结论生成**：输出性能瓶颈总结、风险点清单、优化建议

## 技术栈

- Java 17
- Spring Boot 2.7.18
- MySQL 8.0+
- Redis
- HikariCP
- Micrometer

## 模块结构

- `buscope-storage`: 数据存储层（JPA Entity、Repository）
- `buscope-dsl`: 业务场景 DSL 解析
- `buscope-engine`: 压测执行引擎
- `buscope-collector`: 指标采集模块
- `buscope-analyzer`: 分析与结论生成
- `buscope-api`: REST API 服务

## 快速开始

### 前置要求

- JDK 17+
- Maven 3.6+
- MySQL 8.0+
- Redis

### 启动步骤

1. 创建数据库：
```sql
CREATE DATABASE buscope CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

2. 修改配置文件 `buscope-api/src/main/resources/application.yml` 中的数据库连接信息

3. 启动应用：
```bash
cd buscope-api
mvn spring-boot:run
```

## Docker 部署

### 快速启动

```bash
# 启动所有服务（MySQL + Redis + BUSCOPE API）
docker-compose up -d

# 查看日志
docker-compose logs -f buscope-api

# 停止服务
docker-compose down
```

### 仅启动数据库（开发模式）

```bash
# 启动 MySQL 和 Redis
docker-compose -f docker-compose.dev.yml up -d

# 本地运行应用（需要本地安装 JDK 17+）
cd buscope-api
mvn spring-boot:run
```

### 构建镜像

```bash
docker build -t buscope:latest .
```

## API 使用示例

### 1. 创建场景

```bash
curl -X POST http://localhost:8080/api/scenarios \
  -H "Content-Type: application/json" \
  -d @examples/order-scenario.yaml
```

### 2. 启动压测

```bash
curl -X POST http://localhost:8080/api/executions \
  -H "Content-Type: application/json" \
  -d '{
    "scenarioId": 1,
    "executionName": "订单压测-20241201"
  }'
```

### 3. 查询报告

```bash
curl http://localhost:8080/api/reports/executions/1
```

## 开发计划

- [x] 项目结构搭建
- [x] 数据模型实现
- [x] DSL 解析器实现
- [x] 压测引擎实现
- [x] 指标采集实现
- [x] 分析引擎实现
- [x] REST API 实现
- [x] Docker 支持
