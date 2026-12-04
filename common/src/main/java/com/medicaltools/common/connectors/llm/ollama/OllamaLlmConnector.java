package com.medicaltools.common.connectors.llm.ollama;

import tools.jackson.databind.JsonNode;
import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.ConnectorFailure;
import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.connectors.ollama.OllamaClient;

import java.util.List;
import java.util.Map;

public final class OllamaLlmConnector implements LlmConnector {

    record Message(String role, String content) {}

    record ChatRequest(String model, boolean stream, Map<String, Object> options, List<Message> messages) {}

    // предел длины ответа в токенах: наши ответы — несколько строк, а зациклившаяся модель
    // (бесконечный список кодов) иначе генерирует до таймаута запроса
    static final int MAX_ANSWER_TOKENS = 512;

    private final OllamaClient client;
    private final String model;

    // окно контекста: по умолчанию у Ollama 4096 — запрос выбора кода (весь документ + 80 кандидатов с синонимами)
    // на длинном документе не влезал (HTTP 400, 5336 токенов)
    static final int CONTEXT_TOKENS = 8192;

    public OllamaLlmConnector(OllamaClient client, String model) {
        this.client = client;
        this.model = model;
    }

    @Override
    public String complete(String prompt) {
        ChatRequest request = new ChatRequest(
                model,
                false,
                Map.of("temperature", 0, "num_predict", MAX_ANSWER_TOKENS, "num_ctx", CONTEXT_TOKENS),
                List.of(new Message("user", prompt)));
        return extractContent(client.post("/api/chat", request));
    }

    // {"message":{"role":"assistant","content":"..."}, ...}
    static String extractContent(JsonNode response) {
        JsonNode content = response.path("message").path("content");
        if (!content.isTextual()) {
            throw new ConnectorException(ConnectorFailure.INVALID_RESPONSE,
                    "Unexpected Ollama chat response: " + response);
        }
        return content.asText();
    }
}
