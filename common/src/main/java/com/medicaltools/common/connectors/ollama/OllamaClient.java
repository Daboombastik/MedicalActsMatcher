package com.medicaltools.common.connectors.ollama;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.medicaltools.common.connectors.ConnectorException;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

// общий HTTP/JSON-транспорт для Ollama-коннекторов (chat, embed)
public final class OllamaClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String baseUrl;
    private final Duration requestTimeout;
    private final HttpClient httpClient;

    // таймауты приходят снаружи (из Providers), как и baseUrl: клиент не знает, откуда берутся настройки
    public OllamaClient(String baseUrl, Duration connectTimeout, Duration requestTimeout) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.requestTimeout = requestTimeout;
        this.httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
    }

    public JsonNode post(String path, Object body) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .POST(HttpRequest.BodyPublishers.ofString(MAPPER.writeValueAsString(body)))
                    .uri(URI.create(baseUrl + path))
                    .header("Content-Type", "application/json")
                    .timeout(requestTimeout)   // ответ целиком не пришёл за это время → HttpTimeoutException
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new ConnectorException("Ollama " + path + " returned HTTP " + response.statusCode()
                        + ": " + abbreviate(response.body()));
            }
            return MAPPER.readTree(response.body());
        // HttpConnectTimeoutException extends HttpTimeoutException extends IOException
        } catch (HttpConnectTimeoutException e) {
            throw new ConnectorException("Ollama at " + baseUrl + " did not accept the connection within "
                    + httpClient.connectTimeout().map(Duration::toSeconds).orElse(0L) + " s (is it running?)", e);
        } catch (HttpTimeoutException e) {
            throw new ConnectorException("Ollama did not answer " + path + " within "
                    + requestTimeout.toSeconds() + " s", e);
        } catch (ConnectException e) {
            throw new ConnectorException("Ollama is not reachable at " + baseUrl + " (is it running?)", e);
        } catch (IOException e) {
            throw new ConnectorException("Ollama request to " + baseUrl + path + " failed: " + e, e);
        // в Jackson 3 ошибки JSON unchecked (JacksonException extends RuntimeException) и больше
        // не попадают в catch IOException: без этого кривой ответ Ollama стал бы 500, а не 503
        } catch (JacksonException e) {
            throw new ConnectorException("Ollama " + path + " returned invalid JSON: " + e.getOriginalMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ConnectorException("Ollama request to " + path + " interrupted", e);
        }
    }

    static String abbreviate(String s) {
        return s.length() <= 200 ? s : s.substring(0, 200) + "…";
    }
}
