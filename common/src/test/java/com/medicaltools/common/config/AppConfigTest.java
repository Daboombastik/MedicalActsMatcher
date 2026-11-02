package com.medicaltools.common.config;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AppConfigTest {

    @Test
    void appliesDefaults() {
        AppConfig cfg = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db"));
        assertEquals("/tmp/db", cfg.dbPath());
        assertEquals("sqlite", cfg.dbProvider());
        assertEquals("ollama", cfg.llmProvider());
        assertEquals("ollama", cfg.embeddingProvider());
        assertEquals("http://localhost:11434", cfg.ollamaBaseUrl());
        assertEquals("phi4-mini", cfg.chatModel());
        assertEquals("nomic-embed-text", cfg.embedModel());
    }

    @Test
    void blankValueFallsBackToDefault() {
        AppConfig cfg = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db", "CHAT_MODEL", " "));
        assertEquals("phi4-mini", cfg.chatModel());
    }

    @Test
    void normalizesProviderNames() {
        AppConfig cfg = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db", "LLM_PROVIDER", " Ollama "));
        assertEquals("ollama", cfg.llmProvider());
    }

    // пути — не имена провайдеров: регистр важен (Linux/Docker различают CCAM.xls и ccam.xls)
    @Test
    void keepsFilePathsAsIs() {
        AppConfig cfg = new AppConfig(Map.of(
                "DB_FILE_PATH", "/tmp/db",
                "DOC_FILE_PATH", "./Reports/Report_01.txt",
                "ACTS_FILE_PATH", "./ressources/acts/CCAM_V84_VF.xls"));
        assertEquals("./Reports/Report_01.txt", cfg.docPath());
        assertEquals("./ressources/acts/CCAM_V84_VF.xls", cfg.actsPath());
    }

    @Test
    void filePathsHaveDefaultsWithOriginalCase() {
        AppConfig cfg = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db"));
        assertEquals("./ressources/acts/document", cfg.docPath());
        assertEquals("./ressources/acts/CCAM_V84_VF.xls", cfg.actsPath());
    }

    @Test
    void requiresDbPathAtConstruction() {
        var e = assertThrows(IllegalStateException.class, () -> new AppConfig(Map.of()));
        assertTrue(e.getMessage().contains("DB_FILE_PATH"));
    }
}
