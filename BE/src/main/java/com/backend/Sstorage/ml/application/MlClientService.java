package com.backend.Sstorage.ml.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.http.HttpClient;
import java.util.Map;

@Service
public class MlClientService {

    private final RestClient restClient;
    private final String baseUrl;

    public MlClientService(
            @Value("${app.ml.base-url:http://localhost:8000}") String baseUrl
    ) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .build();
        this.restClient = RestClient.builder()
                .baseUrl(this.baseUrl)
                .requestFactory(new JdkClientHttpRequestFactory(httpClient))
                .build();
    }

    public ResponseEntity<String> get(String mlPath, Map<String, String> queryParams) {
        String uri = buildUri(mlPath, queryParams);
        return execute(HttpMethod.GET, uri, null);
    }

    public ResponseEntity<String> post(String mlPath, Object body) {
        return execute(HttpMethod.POST, mlPath, body);
    }

    public ResponseEntity<String> patch(String mlPath, Object body) {
        return execute(HttpMethod.PATCH, mlPath, body);
    }

    public ResponseEntity<String> delete(String mlPath, Map<String, String> queryParams) {
        String uri = buildUri(mlPath, queryParams);
        return execute(HttpMethod.DELETE, uri, null);
    }

    private String buildUri(String mlPath, Map<String, String> queryParams) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(mlPath);
        if (queryParams != null) {
            queryParams.forEach((key, value) -> {
                if (value != null && !value.isBlank()) {
                    builder.queryParam(key, value);
                }
            });
        }
        return builder.build().encode().toUriString();
    }

    private ResponseEntity<String> execute(HttpMethod method, String uri, Object body) {
        try {
            RestClient.RequestBodySpec spec = restClient.method(method)
                    .uri(uri)
                    .accept(MediaType.APPLICATION_JSON);

            if (body != null) {
                spec = spec.contentType(MediaType.APPLICATION_JSON).body(body);
            }

            ResponseEntity<String> upstream = spec.retrieve().toEntity(String.class);
            return ResponseEntity.status(upstream.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(upstream.getBody() != null ? upstream.getBody() : "{}");
        } catch (RestClientResponseException ex) {
            String payload = ex.getResponseBodyAsString();
            if (payload == null || payload.isBlank()) {
                payload = "{\"detail\":\"ML service trả về lỗi HTTP " + ex.getStatusCode().value() + ".\"}";
            }
            return ResponseEntity.status(ex.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload);
        } catch (ResourceAccessException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"detail\":\"Không thể kết nối tới dịch vụ AI Kho Smart WH. Vui lòng kiểm tra service đang chạy tại "
                            + baseUrl + ".\",\"errorCode\":\"ML_SERVICE_UNAVAILABLE\"}");
        }
    }
}
