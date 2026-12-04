package com.medicaltools.common.config;

import org.junit.jupiter.api.Test;

import com.medicaltools.common.model.Nomenclature;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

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
        assertEquals("qwen3:4b-instruct-2507-q4_K_M", cfg.chatModel());
        assertEquals("bge-m3", cfg.embedModel());
    }

    @Test
    void parsesOllamaTimeouts() {
        AppConfig defaults = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db"));
        assertEquals(Duration.ofSeconds(3), defaults.ollamaConnectTimeout());
        assertEquals(Duration.ofSeconds(120), defaults.ollamaRequestTimeout());

        AppConfig custom = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db", "OLLAMA_REQUEST_TIMEOUT_SECONDS", " 30 "));
        assertEquals(Duration.ofSeconds(30), custom.ollamaRequestTimeout());
    }

    @Test
    void rejectsBadTimeoutsWithVariableName() {
        for (String bad : new String[]{"abc", "0", "-5", "1.5"}) {
            AppConfig cfg = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db", "OLLAMA_REQUEST_TIMEOUT_SECONDS", bad));
            IllegalStateException e = assertThrows(IllegalStateException.class, cfg::ollamaRequestTimeout, bad);
            assertTrue(e.getMessage().contains("OLLAMA_REQUEST_TIMEOUT_SECONDS"), e.getMessage());
        }
    }

    @Test
    void blankValueFallsBackToDefault() {
        AppConfig cfg = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db", "CHAT_MODEL", " "));
        assertEquals("qwen3:4b-instruct-2507-q4_K_M", cfg.chatModel());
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
                "CCAM_FILE_PATH", "./resources/acts/CCAM_V84_VF.xls",
                "CIM10_FILE_PATH", "./resources/cim10/LIBCIM10MULTI.TXT"));
        assertEquals("./Reports/Report_01.txt", cfg.docPath());
        assertEquals(Optional.of("./resources/acts/CCAM_V84_VF.xls"), cfg.nomenclaturePath(Nomenclature.CCAM));
        assertEquals(Optional.of("./resources/cim10/LIBCIM10MULTI.TXT"), cfg.nomenclaturePath(Nomenclature.CIM10));
    }

    @Test
    void filePathsHaveDefaultsWithOriginalCase() {
        AppConfig cfg = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db"));
        assertEquals("./resources/acts/document", cfg.docPath());
        assertEquals(Optional.of("./resources/acts/CCAM_V84_VF.xls"), cfg.nomenclaturePath(Nomenclature.CCAM));
    }

    @Test
    void ccamPathFallsBackToLegacyActsVariable() {
        AppConfig legacy = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db", "ACTS_FILE_PATH", "./old.xls"));
        assertEquals(Optional.of("./old.xls"), legacy.nomenclaturePath(Nomenclature.CCAM));

        AppConfig both = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db",
                "ACTS_FILE_PATH", "./old.xls", "CCAM_FILE_PATH", "./new.xls"));
        assertEquals(Optional.of("./new.xls"), both.nomenclaturePath(Nomenclature.CCAM));
    }

    @Test
    void cim10PathIsOptional() {
        AppConfig cfg = new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db", "CIM10_FILE_PATH", " "));
        assertEquals(Optional.empty(), cfg.nomenclaturePath(Nomenclature.CIM10));
    }

    @Test
    void requiresDbPathAtConstruction() {
        var e = assertThrows(IllegalStateException.class, () -> new AppConfig(Map.of()));
        assertTrue(e.getMessage().contains("DB_FILE_PATH"));
    }

    @Test
    void clamlPathIsOptional() {
        assertEquals(Optional.empty(), new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db")).cim10ClamlPath());
        assertEquals(Optional.of("./c.xml"),
                new AppConfig(Map.of("DB_FILE_PATH", "/tmp/db", "CIM10_CLAML_PATH", "./c.xml")).cim10ClamlPath());
    }
}
