package com.medicaltools.common.providers;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.embedding.ollama.OllamaEmbeddingConnector;
import com.medicaltools.common.connectors.llm.ollama.OllamaLlmConnector;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProvidersTest {

    private static AppConfig config(String db, String llm, String embedding) {
        return new AppConfig(db, "unused", llm, embedding, "http://localhost:11434", "m", "e");
    }

    @Test
    void createsConfiguredConnectors() {
        AppConfig cfg = config("sqlite", "ollama", "ollama");
        assertInstanceOf(OllamaLlmConnector.class, Providers.llm(cfg));
        assertInstanceOf(OllamaEmbeddingConnector.class, Providers.embedding(cfg));
    }

    @Test
    void unknownProviderFailsWithClearMessage() {
        var e = assertThrows(IllegalArgumentException.class,
                () -> Providers.llm(config("sqlite", "claude", "ollama")));
        assertTrue(e.getMessage().contains("LLM_PROVIDER"));
        assertTrue(e.getMessage().contains("claude"));
        assertThrows(IllegalArgumentException.class, () -> Providers.db(config("postgres", "ollama", "ollama")));
        assertThrows(IllegalArgumentException.class, () -> Providers.embedding(config("sqlite", "ollama", "x")));
    }
}
