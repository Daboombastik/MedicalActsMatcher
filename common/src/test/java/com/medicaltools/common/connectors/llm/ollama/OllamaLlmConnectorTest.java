package com.medicaltools.common.connectors.llm.ollama;

import tools.jackson.databind.ObjectMapper;
import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.ConnectorFailure;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OllamaLlmConnectorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void extractsMessageContent() throws Exception {
        String json = """
                {"model":"phi4-mini","created_at":"2026-01-01T00:00:00Z",
                 "message":{"role":"assistant","content":"DDAF006"},
                 "done":true}""";
        assertEquals("DDAF006", OllamaLlmConnector.extractContent(mapper.readTree(json)));
    }

    @Test
    void reportsAnswerCutByLength() throws Exception {
        String json = "{\"message\":{\"content\":\"a\"},\"done_reason\":\"%s\"}";
        assertTrue(OllamaLlmConnector.toAnswer(mapper.readTree(json.formatted("length"))).truncated());
        assertFalse(OllamaLlmConnector.toAnswer(mapper.readTree(json.formatted("stop"))).truncated());
    }

    @Test
    void rejectsUnexpectedResponse() throws Exception {
        ConnectorException e = assertThrows(ConnectorException.class,
                () -> OllamaLlmConnector.extractContent(mapper.readTree("{\"error\":\"model not found\"}")));
        assertEquals(ConnectorFailure.INVALID_RESPONSE, e.failure());
    }

    @Test
    void serializesChatRequest() throws Exception {
        var request = new OllamaLlmConnector.ChatRequest("phi4-mini", false,
                java.util.Map.of("temperature", 0),
                java.util.List.of(new OllamaLlmConnector.Message("user", "«é» \"q\"\n")));
        var node = mapper.readTree(mapper.writeValueAsString(request));
        assertEquals("phi4-mini", node.path("model").asText());
        assertFalse(node.path("stream").asBoolean());
        assertEquals("«é» \"q\"\n", node.path("messages").path(0).path("content").asText());
    }
}
