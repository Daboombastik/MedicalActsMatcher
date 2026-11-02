package com.medicaltools.common.providers;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.connectors.db.sqlite.SqliteNomenclatureDbConnector;
import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.connectors.embedding.ollama.OllamaEmbeddingConnector;
import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.connectors.llm.ollama.OllamaLlmConnector;
import com.medicaltools.common.connectors.ollama.OllamaClient;

// единственное место, которое знает конкретные реализации коннекторов.
// новый провайдер = новый класс-коннектор + ветка case здесь
public final class Providers {

    private Providers() {}

    public static NomenclatureDbConnector db(AppConfig cfg) {
        return switch (cfg.dbProvider()) {
            case "sqlite" -> new SqliteNomenclatureDbConnector(cfg.dbPath());
            default -> throw unknown("DB_PROVIDER", cfg.dbProvider(), "sqlite");
        };
    }

    public static LlmConnector llm(AppConfig cfg) {
        return switch (cfg.llmProvider()) {
            case "ollama" -> new OllamaLlmConnector(new OllamaClient(cfg.ollamaBaseUrl()), cfg.chatModel());
            default -> throw unknown("LLM_PROVIDER", cfg.llmProvider(), "ollama");
        };
    }

    public static EmbeddingConnector embedding(AppConfig cfg) {
        return switch (cfg.embeddingProvider()) {
            case "ollama" -> new OllamaEmbeddingConnector(new OllamaClient(cfg.ollamaBaseUrl()), cfg.embedModel());
            default -> throw unknown("EMBEDDING_PROVIDER", cfg.embeddingProvider(), "ollama");
        };
    }

    private static IllegalArgumentException unknown(String variable, String value, String supported) {
        return new IllegalArgumentException(
                "Unknown " + variable + " '" + value + "'. Supported: " + supported);
    }
}
