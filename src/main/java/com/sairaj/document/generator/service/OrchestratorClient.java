package com.sairaj.document.generator.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.UUID;

/**
 * Direct HTTP callback to the document orchestrator.
 * The generated binary is too large for an SQS message, so SQS is used only
 * for job dispatch and the result is returned over HTTP.
 */
@Service
public class OrchestratorClient {

    private static final MediaType XLSX_MEDIA_TYPE =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final RestClient restClient;
    private final String internalApiKey;

    public OrchestratorClient(@Value("${orchestrator.base-url}") String baseUrl,
                              @Value("${internal.api-key}") String internalApiKey) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
        this.internalApiKey = internalApiKey;
    }

    public void deliver(UUID jobId, String fileType, byte[] report) {
        restClient.post()
                .uri("/internal/reports/{jobId}/result", jobId)
                .header("X-Internal-Api-Key", internalApiKey)
                .contentType(mediaTypeFor(fileType))
                .body(report)
                .retrieve()
                .toBodilessEntity();
    }

    public void fail(UUID jobId, String message) {
        restClient.post()
                .uri("/internal/reports/{jobId}/failure", jobId)
                .header("X-Internal-Api-Key", internalApiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", message == null ? "Unknown generation error" : message))
                .retrieve()
                .toBodilessEntity();
    }

    private MediaType mediaTypeFor(String fileType) {
        if ("xlsx".equalsIgnoreCase(fileType)) {
            return XLSX_MEDIA_TYPE;
        }
        return MediaType.APPLICATION_PDF;
    }
}
