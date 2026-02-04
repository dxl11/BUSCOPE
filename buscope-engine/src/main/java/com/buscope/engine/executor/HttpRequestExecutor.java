package com.buscope.engine.executor;

import lombok.extern.slf4j.Slf4j;
import org.apache.http.client.methods.*;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@Slf4j
public class HttpRequestExecutor {

    private final CloseableHttpClient httpClient;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    public HttpRequestExecutor() {
        this.httpClient = HttpClients.createDefault();
        this.objectMapper = new com.fasterxml.jackson.databind.ObjectMapper();
    }

    public HttpResponse execute(String method, String url, Map<String, String> headers, 
                               Map<String, Object> body) {
        long startTime = System.currentTimeMillis();
        HttpResponse response = new HttpResponse();
        
        try {
            HttpRequestBase request = createRequest(method, url, body);
            
            if (headers != null) {
                for (Map.Entry<String, String> header : headers.entrySet()) {
                    request.setHeader(header.getKey(), header.getValue());
                }
            }

            try (CloseableHttpResponse httpResponse = httpClient.execute(request)) {
                response.setStatusCode(httpResponse.getStatusLine().getStatusCode());
                response.setBody(EntityUtils.toString(httpResponse.getEntity()));
                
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
            response.setDurationMs((int) (System.currentTimeMillis() - startTime));
        }

        return response;
    }

    private HttpRequestBase createRequest(String method, String url, Map<String, Object> body) throws Exception {
        String upperMethod = method.toUpperCase();
        
        switch (upperMethod) {
            case "GET":
                return new HttpGet(url);
            case "POST":
                HttpPost post = new HttpPost(url);
                if (body != null && !body.isEmpty()) {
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

    public static class HttpResponse {
        private int statusCode;
        private String body;
        private boolean error;
        private String errorMessage;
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
