package com.medicaltools.common.connectors.ollama;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medicaltools.common.connectors.ConnectorException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

// общий HTTP/JSON-транспорт для Ollama-коннекторов (chat, embed)
public final class OllamaClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String baseUrl;
    private final HttpClient httpClient;

    public OllamaClient(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.httpClient = HttpClient.newHttpClient();
    }

    public JsonNode post(String path, Object body) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(body)))
                    .uri(URI.create(baseUrl + path))
                    .header("Content-Type", "application/json")
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new ConnectorException("Ollama " + path + " returned HTTP " + response.statusCode()
                        + ": " + abbreviate(response.body()));
            }
            return MAPPER.readTree(response.body());
        } catch (ConnectException e) {
            throw new ConnectorException("Ollama is not reachable at " + baseUrl + " (is it running?)", e);
        } catch (IOException e) {
            throw new ConnectorException("Ollama request to " + baseUrl + path + " failed: " + e, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ConnectorException("Ollama request to " + path + " interrupted", e);
        }
    }

    static String abbreviate(String s) {
        return s.length() <= 200 ? s : s.substring(0, 200) + "…";
    }
}
