-- 压测场景
CREATE TABLE IF NOT EXISTS bus_scope_scenario (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    dsl_content TEXT NOT NULL,
    status VARCHAR(20) DEFAULT 'DRAFT',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 场景步骤（一个场景包含多个步骤）
CREATE TABLE IF NOT EXISTS bus_scope_scenario_step (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    scenario_id BIGINT NOT NULL,
    step_order INT NOT NULL,
    step_type VARCHAR(50) NOT NULL,
    step_config JSON,
    depends_on VARCHAR(500),
    FOREIGN KEY (scenario_id) REFERENCES bus_scope_scenario(id) ON DELETE CASCADE,
    INDEX idx_scenario_order (scenario_id, step_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 压测执行记录
CREATE TABLE IF NOT EXISTS bus_scope_execution (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    scenario_id BIGINT NOT NULL,
    execution_name VARCHAR(200),
    start_time TIMESTAMP(6),
    end_time TIMESTAMP(6),
    status VARCHAR(20) DEFAULT 'RUNNING',
    config JSON,
    FOREIGN KEY (scenario_id) REFERENCES bus_scope_scenario(id),
    INDEX idx_status (status),
    INDEX idx_start_time (start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- API 请求指标
CREATE TABLE IF NOT EXISTS bus_scope_api_metric (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    execution_id BIGINT NOT NULL,
    step_id BIGINT,
    request_id VARCHAR(100) NOT NULL,
    start_time TIMESTAMP(6) NOT NULL,
    end_time TIMESTAMP(6),
    duration_ms INT,
    status_code INT,
    error_message TEXT,
    INDEX idx_exec_step (execution_id, step_id),
    INDEX idx_time (start_time),
    INDEX idx_request_id (request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- SQL 执行指标
CREATE TABLE IF NOT EXISTS bus_scope_sql_metric (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    execution_id BIGINT NOT NULL,
    request_id VARCHAR(100),
    sql_hash VARCHAR(64),
    sql_template TEXT,
    start_time TIMESTAMP(6) NOT NULL,
    end_time TIMESTAMP(6),
    duration_ms INT,
    rows_scanned BIGINT,
    rows_returned BIGINT,
    index_used VARCHAR(500),
    lock_wait_ms INT DEFAULT 0,
    INDEX idx_exec_req (execution_id, request_id),
    INDEX idx_sql_hash (sql_hash),
    INDEX idx_time (start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 系统指标快照（按时间窗口聚合）
CREATE TABLE IF NOT EXISTS bus_scope_system_metric (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    execution_id BIGINT NOT NULL,
    metric_time TIMESTAMP(6) NOT NULL,
    cpu_usage DECIMAL(5,2),
    memory_used_mb BIGINT,
    gc_count INT DEFAULT 0,
    gc_time_ms INT DEFAULT 0,
    thread_count INT,
    connection_pool_active INT,
    connection_pool_idle INT,
    INDEX idx_exec_time (execution_id, metric_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 指标关联表（建立请求与系统事件的关联）
CREATE TABLE IF NOT EXISTS bus_scope_metric_correlation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    execution_id BIGINT NOT NULL,
    request_id VARCHAR(100) NOT NULL,
    correlation_type VARCHAR(50) NOT NULL,
    correlation_id BIGINT,
    impact_ms INT,
    INDEX idx_exec_req (execution_id, request_id),
    INDEX idx_type (correlation_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
