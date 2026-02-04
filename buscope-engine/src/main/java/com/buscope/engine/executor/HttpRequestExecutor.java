package com.buscope.engine.executor;

import lombok.extern.slf4j.Slf4j;
import org.apache.http.client.methods.*;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * HTTP 请求执行器
 * 
 * <p>负责执行 HTTP 请求，支持 GET、POST、PUT、DELETE 等方法。
 * 记录请求的执行时间和响应状态，供性能分析使用。</p>
 * 
 * @author BUSCOPE
 */
@Component
@Slf4j
public class HttpRequestExecutor {

    /** HTTP 客户端，用于发送请求 */
    private final CloseableHttpClient httpClient;
    /** JSON 对象映射器，用于序列化请求体 */
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    /**
     * 构造函数，初始化 HTTP 客户端和 JSON 映射器
     */
    public HttpRequestExecutor() {
        this.httpClient = HttpClients.createDefault();
        this.objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();
    }

    /**
     * 执行 HTTP 请求
     * 
     * <p>发送 HTTP 请求并记录执行时间、状态码和响应体。
     * 状态码 >= 400 的响应会被标记为错误。</p>
     * 
     * @param method HTTP 方法（GET、POST、PUT、DELETE）
     * @param url 请求 URL（支持变量替换，如 ${variable}）
     * @param headers HTTP 请求头
     * @param body 请求体（Map 格式，会被序列化为 JSON）
     * @return HTTP 响应对象，包含状态码、响应体、执行时间等信息
     */
    public HttpResponse execute(String method, String url, Map<String, String> headers, 
                               Map<String, Object> body) {
        long startTime = System.currentTimeMillis();
        HttpResponse response = new HttpResponse();
        
        try {
            // 创建 HTTP 请求对象
            HttpRequestBase request = createRequest(method, url, body);
            
            // 设置请求头
            if (headers != null) {
                for (Map.Entry<String, String> header : headers.entrySet()) {
                    request.setHeader(header.getKey(), header.getValue());
                }
            }

            // 执行请求并获取响应
            try (CloseableHttpResponse httpResponse = httpClient.execute(request)) {
                response.setStatusCode(httpResponse.getStatusLine().getStatusCode());
                response.setBody(EntityUtils.toString(httpResponse.getEntity()));
                
                // 状态码 >= 400 视为错误
                if (httpResponse.getStatusLine().getStatusCode() >= 400) {
                    response.setError(true);
                    response.setErrorMessage("HTTP " + httpResponse.getStatusLine().getStatusCode());
                }
            }
        } catch (Exception e) {
            log.error("HTTP request failed: {} {}", method, url, e);
            response.setError(true);
            response.setErrorMessage(e.getMessage());
        } finally {
            // 计算执行时间
            response.setDurationMs((int) (System.currentTimeMillis() - startTime));
        }

        return response;
    }

    /**
     * 创建 HTTP 请求对象
     * 
     * <p>根据 HTTP 方法创建对应的请求对象：
     * <ul>
     *   <li>GET/DELETE：无请求体</li>
     *   <li>POST/PUT：将 body Map 序列化为 JSON 作为请求体</li>
     * </ul></p>
     * 
     * @param method HTTP 方法
     * @param url 请求 URL
     * @param body 请求体（Map 格式）
     * @return HTTP 请求对象
     * @throws Exception 如果方法不支持或序列化失败
     */
    private HttpRequestBase createRequest(String method, String url, Map<String, Object> body) throws Exception {
        String upperMethod = method.toUpperCase();
        
        switch (upperMethod) {
            case "GET":
                return new HttpGet(url);
            case "POST":
                HttpPost post = new HttpPost(url);
                if (body != null && !body.isEmpty()) {
                    // 将 Map 序列化为 JSON 字符串
                    String jsonBody = objectMapper.writeValueAsString(body);
                    post.setEntity(new StringEntity(jsonBody, "UTF-8"));
                    post.setHeader("Content-Type", "application/json");
                }
                return post;
            case "PUT":
                HttpPut put = new HttpPut(url);
                if (body != null && !body.isEmpty()) {
                    String jsonBody = objectMapper.writeValueAsString(body);
                    put.setEntity(new StringEntity(jsonBody, "UTF-8"));
                    put.setHeader("Content-Type", "application/json");
                }
                return put;
            case "DELETE":
                return new HttpDelete(url);
            default:
                throw new IllegalArgumentException("Unsupported HTTP method: " + method);
        }
    }

    /**
     * HTTP 响应对象
     * 
     * <p>包含 HTTP 请求的执行结果</p>
     */
    public static class HttpResponse {
        /** HTTP 状态码 */
        private int statusCode;
        /** 响应体（JSON 字符串） */
        private String body;
        /** 是否发生错误 */
        private boolean error;
        /** 错误消息 */
        private String errorMessage;
        /** 执行耗时（毫秒） */
        private int durationMs;

        // Getters and setters
        public int getStatusCode() { return statusCode; }
        public void setStatusCode(int statusCode) { this.statusCode = statusCode; }
        
        public String getBody() { return body; }
        public void setBody(String body) { this.body = body; }
        
        public boolean isError() { return error; }
        public void setError(boolean error) { this.error = error; }
        
        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
        
        public int getDurationMs() { return durationMs; }
        public void setDurationMs(int durationMs) { this.durationMs = durationMs; }
    }
}
