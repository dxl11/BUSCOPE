package com.buscope.engine.executor;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
public class SqlRequestExecutor {

    private final Map<String, DataSource> dataSources = new HashMap<>();

    public void registerDataSource(String name, DataSource dataSource) {
        dataSources.put(name, dataSource);
    }

    public SqlResponse execute(String datasourceName, String sql, List<Object> params) {
        long startTime = System.currentTimeMillis();
        SqlResponse response = new SqlResponse();
        
        DataSource dataSource = dataSources.get(datasourceName);
        if (dataSource == null) {
            response.setError(true);
            response.setErrorMessage("DataSource not found: " + datasourceName);
            return response;
        }

        try (Connection conn = dataSource.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            
            // Set parameters
            if (params != null) {
                for (int i = 0; i < params.size(); i++) {
                    stmt.setObject(i + 1, params.get(i));
                }
            }

            // Execute query
            boolean isQuery = stmt.execute();
            
            if (isQuery) {
                // SELECT query
                try (ResultSet rs = stmt.getResultSet()) {
                    List<Map<String, Object>> rows = new ArrayList<>();
                    ResultSetMetaData metaData = rs.getMetaData();
                    int columnCount = metaData.getColumnCount();
                    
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
                // UPDATE/INSERT/DELETE
                int affectedRows = stmt.getUpdateCount();
                response.setAffectedRows(affectedRows);
            }
            
        } catch (SQLException e) {
            log.error("SQL execution failed", e);
            response.setError(true);
            response.setErrorMessage(e.getMessage());
        } finally {
            response.setDurationMs((int) (System.currentTimeMillis() - startTime));
        }

        return response;
    }

    public static class SqlResponse {
        private List<Map<String, Object>> rows;
        private int affectedRows;
        private Long rowsReturned;
        private Long rowsScanned;
        private boolean error;
        private String errorMessage;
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
