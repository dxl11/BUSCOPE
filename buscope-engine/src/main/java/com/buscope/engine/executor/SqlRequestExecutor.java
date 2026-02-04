package com.buscope.engine.executor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * SQL 请求执行器
 * 
 * <p>负责执行 SQL 语句，支持查询和更新操作。
 * 记录 SQL 执行时间、影响行数等信息，供性能分析使用。</p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class SqlRequestExecutor {

    /** 数据源映射：数据源名称 -> DataSource 对象 */
    private final Map<String, DataSource> dataSources = new HashMap<>();

    /**
     * 注册数据源
     * 
     * <p>将数据源注册到执行器中，后续可以通过名称访问</p>
     * 
     * @param name 数据源名称
     * @param dataSource 数据源对象
     */
    public void registerDataSource(String name, DataSource dataSource) {
        dataSources.put(name, dataSource);
    }

    /**
     * 执行 SQL 语句
     * 
     * <p>支持两种类型的 SQL：
     * <ul>
     *   <li>查询语句（SELECT）：返回结果集，转换为 Map 列表</li>
     *   <li>更新语句（INSERT/UPDATE/DELETE）：返回影响行数</li>
     * </ul></p>
     * 
     * @param datasourceName 数据源名称
     * @param sql SQL 语句（支持 PreparedStatement 参数占位符 ?）
     * @param params SQL 参数列表
     * @return SQL 执行结果，包含结果集、影响行数、执行时间等
     */
    public SqlResponse execute(String datasourceName, String sql, List<Object> params) {
        long startTime = System.currentTimeMillis();
        SqlResponse response = new SqlResponse();
        
        // 查找数据源
        DataSource dataSource = dataSources.get(datasourceName);
        if (dataSource == null) {
            response.setError(true);
            response.setErrorMessage("DataSource not found: " + datasourceName);
            return response;
        }

        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            // 设置 SQL 参数
            if (params != null) {
                for (int i = 0; i < params.size(); i++) {
                    stmt.setObject(i + 1, params.get(i));
                }
            }

            // 执行 SQL：execute() 返回 true 表示是查询，false 表示是更新
            boolean isQuery = stmt.execute();
            
            if (isQuery) {
                // SELECT 查询：处理结果集
                try (ResultSet rs = stmt.getResultSet()) {
                    List<Map<String, Object>> rows = new ArrayList<>();
                    ResultSetMetaData metaData = rs.getMetaData();
                    int columnCount = metaData.getColumnCount();
                    
                    // 将结果集转换为 Map 列表
                    while (rs.next()) {
                        Map<String, Object> row = new HashMap<>();
                        for (int i = 1; i <= columnCount; i++) {
                            row.put(metaData.getColumnName(i), rs.getObject(i));
                        }
                        rows.add(row);
                    }
                    response.setRows(rows);
                    response.setRowsReturned((long) rows.size());
                }
            } else {
                // UPDATE/INSERT/DELETE：获取影响行数
                int affectedRows = stmt.getUpdateCount();
                response.setAffectedRows(affectedRows);
            }
            
        } catch (SQLException e) {
            log.error("SQL execution failed", e);
            response.setError(true);
            response.setErrorMessage(e.getMessage());
        } finally {
            // 计算执行时间
            response.setDurationMs((int) (System.currentTimeMillis() - startTime));
        }

        return response;
    }

    /**
     * SQL 执行响应对象
     * 
     * <p>包含 SQL 执行的结果信息</p>
     */
    public static class SqlResponse {
        /** 查询结果行列表（SELECT 查询） */
        private List<Map<String, Object>> rows;
        /** 影响行数（UPDATE/INSERT/DELETE） */
        private int affectedRows;
        /** 返回行数（SELECT 查询） */
        private Long rowsReturned;
        /** 扫描行数（需要 EXPLAIN 获取，当前未实现） */
        private Long rowsScanned;
        /** 是否发生错误 */
        private boolean error;
        /** 错误消息 */
        private String errorMessage;
        /** 执行耗时（毫秒） */
        private int durationMs;

        // Getters and setters
        public List<Map<String, Object>> getRows() { return rows; }
        public void setRows(List<Map<String, Object>> rows) { this.rows = rows; }
        
        public int getAffectedRows() { return affectedRows; }
        public void setAffectedRows(int affectedRows) { this.affectedRows = affectedRows; }
        
        public Long getRowsReturned() { return rowsReturned; }
        public void setRowsReturned(Long rowsReturned) { this.rowsReturned = rowsReturned; }
        
        public Long getRowsScanned() { return rowsScanned; }
        public void setRowsScanned(Long rowsScanned) { this.rowsScanned = rowsScanned; }
        
        public boolean isError() { return error; }
        public void setError(boolean error) { this.error = error; }
        
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
        
        public int getDurationMs() { return durationMs; }
        public void setDurationMs(int durationMs) { this.durationMs = durationMs; }
    }
}
