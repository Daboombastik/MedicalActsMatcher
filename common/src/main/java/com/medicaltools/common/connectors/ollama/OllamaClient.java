package com.medicaltools.common.connectors.ollama;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.ConnectorFailure;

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

    private final String errorPrefix;
    private final String baseUrl;
    private final Duration requestTimeout;
    private final HttpClient httpClient;

    // name — роль клиента ("LLM", "Embedding"): один класс обслуживает оба коннектора, и в ошибке
    // должно быть видно, какой из них упал. Остальное (URL, таймауты) приходит из конфига через Providers
    // и пишется в лог при старте — в сообщениях об ошибках его не повторяем
    public OllamaClient(String name, String baseUrl, Duration connectTimeout, Duration requestTimeout) {
        this.errorPrefix = name + " connector error: ";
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
                // код и тело известны только сейчас, в конфиге их нет — оставляем в сообщении
                // (например, HTTP 404 {"error":"model 'qwen3:4b' not found"})
                throw new ConnectorException(ConnectorFailure.HTTP_ERROR,
                        errorPrefix + "HTTP " + response.statusCode() + " " + abbreviate(response.body()));
            }
            return MAPPER.readTree(response.body());
        // JacksonException в Jackson 3 unchecked (extends RuntimeException) — ловим явно,
        // иначе кривой ответ Ollama стал бы 500, а не 503.
        // ConnectorException для не-2xx сюда не попадает: она не IOException и не JacksonException
        } catch (IOException | InterruptedException | JacksonException e) {
            throw toConnectorException(e);
        }
    }

    // короткое сообщение для пользователя; подробности — в cause (ErrorHandlers логирует стектрейс)
    private ConnectorException toConnectorException(Exception e) {
        // порядок важен: подклассы раньше суперклассов, иначе компилятор скажет "dominated by a preceding case label".
        // HttpConnectTimeoutException extends HttpTimeoutException extends IOException
        ConnectorFailure failure = switch (e) {
            case HttpConnectTimeoutException ex -> ConnectorFailure.CONNECTION_TIMEOUT;
            case HttpTimeoutException ex -> ConnectorFailure.REQUEST_TIMEOUT;
            case ConnectException ex -> ConnectorFailure.NOT_REACHABLE;
            case JacksonException ex -> ConnectorFailure.INVALID_RESPONSE;
            case InterruptedException ex -> {
                Thread.currentThread().interrupt();   // восстановить флаг прерывания — поэтому блок с yield
                yield ConnectorFailure.INTERRUPTED;
            }
            // Exception не sealed — default обязателен; сюда попадают прочие IOException
            default -> ConnectorFailure.FAILED;
        };
        return new ConnectorException(failure, errorPrefix + failure.description(), e);
    }

    static String abbreviate(String s) {
        return s.length() <= 200 ? s : s.substring(0, 200) + "…";
    }
}
