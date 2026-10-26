package com.medicaltools.common.config;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AppConfigTest {

    @Test
    void appliesDefaults() {
        AppConfig cfg = AppConfig.from(Map.of("DB_FILE_PATH", "/tmp/db")::get);
        assertEquals("sqlite", cfg.dbProvider());
        assertEquals("ollama", cfg.llmProvider());
        assertEquals("ollama", cfg.embeddingProvider());
        assertEquals("http://localhost:11434", cfg.ollamaBaseUrl());
        assertEquals("phi4-mini", cfg.chatModel());
        assertEquals("nomic-embed-text", cfg.embedModel());
    }

    @Test
    void normalizesProviderNames() {
        AppConfig cfg = AppConfig.from(Map.of("DB_FILE_PATH", "/tmp/db", "LLM_PROVIDER", " Ollama ")::get);
        assertEquals("ollama", cfg.llmProvider());
    }

    @Test
    void requiresDbPath() {
        assertThrows(IllegalStateException.class, () -> AppConfig.from(Map.<String, String>of()::get));
    }
}
