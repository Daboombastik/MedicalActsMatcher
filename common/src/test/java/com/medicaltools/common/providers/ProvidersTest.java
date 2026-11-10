package com.medicaltools.common.providers;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.embedding.ollama.OllamaEmbeddingConnector;
import com.medicaltools.common.connectors.llm.ollama.OllamaLlmConnector;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ProvidersTest {

    // DB_FILE_PATH обязателен; остальное — только то, что переопределяет тест
    private static AppConfig config(Map<String, String> overrides) {
        Map<String, String> env = new HashMap<>(Map.of("DB_FILE_PATH", "unused"));
        env.putAll(overrides);
        return new AppConfig(env);
    }

    @Test
    void createsDefaultConnectors() {
        AppConfig cfg = config(Map.of());
        assertInstanceOf(OllamaLlmConnector.class, Providers.llm(cfg));
        assertInstanceOf(OllamaEmbeddingConnector.class, Providers.embedding(cfg));
    }

    @Test
    void unknownProviderFailsWithClearMessage() {
        var e = assertThrows(IllegalArgumentException.class,
                () -> Providers.llm(config(Map.of("LLM_PROVIDER", "claude"))));
        assertTrue(e.getMessage().contains("LLM_PROVIDER"));
        assertTrue(e.getMessage().contains("claude"));

        var db = assertThrows(IllegalArgumentException.class,
                () -> Providers.db(config(Map.of("DB_PROVIDER", "postgres"))));
        assertTrue(db.getMessage().contains("postgres"));

        var emb = assertThrows(IllegalArgumentException.class,
                () -> Providers.embedding(config(Map.of("EMBEDDING_PROVIDER", "x"))));
        assertTrue(emb.getMessage().contains("EMBEDDING_PROVIDER"));
    }
}
