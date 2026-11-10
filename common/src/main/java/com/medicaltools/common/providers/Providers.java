package com.medicaltools.common.providers;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.connectors.db.sqlite.SqliteNomenclatureDbConnector;
import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.connectors.embedding.ollama.OllamaEmbeddingConnector;
import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.connectors.llm.ollama.OllamaLlmConnector;
import com.medicaltools.common.connectors.ollama.OllamaClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// единственное место, которое знает конкретные реализации коннекторов.
// новый провайдер = новый класс-коннектор + ветка case здесь
public final class Providers {

    private static final Logger log = LoggerFactory.getLogger(Providers.class);

    private Providers() {}

    public static NomenclatureDbConnector db(AppConfig cfg) {
        return switch (cfg.dbProvider()) {
            case "sqlite" -> {
                log.info("DB connector: sqlite, file {}", cfg.dbPath());
                yield new SqliteNomenclatureDbConnector(cfg.dbPath());
            }
            default -> throw unknown("DB_PROVIDER", cfg.dbProvider(), "sqlite");
        };
    }

    public static LlmConnector llm(AppConfig cfg) {
        return switch (cfg.llmProvider()) {
            case "ollama" -> new OllamaLlmConnector(ollamaClient("LLM", cfg, cfg.chatModel()), cfg.chatModel());
            default -> throw unknown("LLM_PROVIDER", cfg.llmProvider(), "ollama");
        };
    }

    public static EmbeddingConnector embedding(AppConfig cfg) {
        return switch (cfg.embeddingProvider()) {
            case "ollama" -> new OllamaEmbeddingConnector(ollamaClient("Embedding", cfg, cfg.embedModel()), cfg.embedModel());
            default -> throw unknown("EMBEDDING_PROVIDER", cfg.embeddingProvider(), "ollama");
        };
    }

    // вся конфигурация коннектора — один раз в лог при создании; сообщения об ошибках её не повторяют
    private static OllamaClient ollamaClient(String name, AppConfig cfg, String model) {
        log.info("{} connector: ollama, model {}, {}, connect timeout {} s, request timeout {} s",
                name, model, cfg.ollamaBaseUrl(),
                cfg.ollamaConnectTimeout().toSeconds(), cfg.ollamaRequestTimeout().toSeconds());
        return new OllamaClient(name, cfg.ollamaBaseUrl(), cfg.ollamaConnectTimeout(), cfg.ollamaRequestTimeout());
    }

    private static IllegalArgumentException unknown(String variable, String value, String supported) {
        return new IllegalArgumentException(
                "Unknown " + variable + " '" + value + "'. Supported: " + supported);
    }
}
