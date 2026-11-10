package com.medicaltools.common.connectors.ollama;

import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.ConnectorFailure;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// настоящий HTTP-сервер из JDK вместо Ollama: проверяем таймауты и ошибки без запущенной Ollama
class OllamaClientTest {

    private static final Duration CONNECT = Duration.ofSeconds(2);

    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    // сервер, который на /slow отвечает через delayMs, на /ok — сразу
    private String startServer(long delayMs) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", exchange -> respond(exchange, 200, "{\"done\":true}"));
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, "{}");
        });
        server.createContext("/fail", exchange -> respond(exchange, 500, "model not found"));
        server.createContext("/html", exchange -> respond(exchange, 200, "<html>proxy error</html>"));
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        try (exchange) {
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        } catch (IOException ignored) {
            // клиент уже ушёл по таймауту — это и проверяем
        }
    }

    @Test
    void returnsParsedJson() throws IOException {
        OllamaClient client = new OllamaClient("LLM", startServer(0), CONNECT, Duration.ofSeconds(5));
        assertTrue(client.post("/ok", Map.of()).path("done").asBoolean());
    }

    @Test
    void slowAnswerBecomesConnectorExceptionWithTimeoutInMessage() throws IOException {
        OllamaClient client = new OllamaClient("LLM", startServer(3_000), CONNECT, Duration.ofSeconds(1));

        long started = System.nanoTime();
        ConnectorException e = assertThrows(ConnectorException.class, () -> client.post("/slow", Map.of()));
        long elapsedMs = (System.nanoTime() - started) / 1_000_000;

        assertEquals(ConnectorFailure.REQUEST_TIMEOUT, e.failure());
        assertEquals("LLM connector error: request timeout", e.getMessage());   // текст видит пользователь
        assertInstanceOf(java.net.http.HttpTimeoutException.class, e.getCause());   // подробности — в cause
        assertTrue(elapsedMs < 2_500, "должны были сдаться через ~1 с, а ждали " + elapsedMs + " мс");
    }

    @Test
    void non2xxBecomesConnectorException() throws IOException {
        OllamaClient client = new OllamaClient("LLM", startServer(0), CONNECT, Duration.ofSeconds(5));
        ConnectorException e = assertThrows(ConnectorException.class, () -> client.post("/fail", Map.of()));
        assertEquals(ConnectorFailure.HTTP_ERROR, e.failure());
        assertEquals("LLM connector error: HTTP 500 model not found", e.getMessage());
    }

    @Test
    void invalidJsonBecomesConnectorException() throws IOException {
        OllamaClient client = new OllamaClient("LLM", startServer(0), CONNECT, Duration.ofSeconds(5));
        ConnectorException e = assertThrows(ConnectorException.class, () -> client.post("/html", Map.of()));
        assertEquals(ConnectorFailure.INVALID_RESPONSE, e.failure());
        assertEquals("LLM connector error: invalid response", e.getMessage());
    }

    @Test
    void closedPortBecomesNotReachable() throws IOException {
        int freePort;
        try (ServerSocket socket = new ServerSocket(0)) {
            freePort = socket.getLocalPort();   // порт свободен, но никто не слушает
        }
        OllamaClient client = new OllamaClient("LLM", "http://127.0.0.1:" + freePort, CONNECT, Duration.ofSeconds(5));
        ConnectorException e = assertThrows(ConnectorException.class, () -> client.post("/ok", Map.of()));
        assertEquals(ConnectorFailure.NOT_REACHABLE, e.failure());
        assertEquals("LLM connector error: not reachable (is it running?)", e.getMessage());
    }
}
