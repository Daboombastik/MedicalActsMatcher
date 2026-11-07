package com.medicaltools.common.config;

import java.util.Locale;
import java.util.Map;

// настройки из словаря (обычно — переменные окружения); значения читаются через именованные методы,
// поэтому перепутать параметры при создании нельзя
public final class AppConfig {

    private final Map<String, String> env;

    public AppConfig(Map<String, String> env) {
        this.env = Map.copyOf(env);
        // обязательные переменные проверяем сразу при старте, а не при первом обращении
        dbPath();
    }

    public static AppConfig fromEnv() {
        return new AppConfig(System.getenv());
    }

    public String dbPath()            { return require("DB_FILE_PATH"); }
    public String docPath()           { return orDefault("DOC_FILE_PATH", "./ressources/acts/document");}
    public String actsPath()          { return orDefault("ACTS_FILE_PATH", "./ressources/acts/CCAM_V84_VF.xls");}
    public String dbProvider()        { return provider("DB_PROVIDER", "sqlite"); }
    public String llmProvider()       { return provider("LLM_PROVIDER", "ollama"); }
    public String embeddingProvider() { return provider("EMBEDDING_PROVIDER", "ollama"); }
    public String ollamaBaseUrl()     { return orDefault("OLLAMA_BASE_URL", "http://localhost:11434"); }
    public String chatModel()         { return orDefault("CHAT_MODEL", "phi4-mini"); }
    public String embedModel()        { return orDefault("EMBED_MODEL", "nomic-embed-text"); }
    public String serverPort()        { return orDefault("SERVER_PORT", "7070"); }

    public static String requireEnv(String name) {
        return require(System.getenv(), name);
    }

    private String require(String name) {
        return require(env, name);
    }

    private static String require(Map<String, String> env, String name) {
        String value = env.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }
        return value;
    }

    private String orDefault(String name, String defaultValue) {
        String value = env.get(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private String provider(String name, String defaultValue) {
        return orDefault(name, defaultValue).trim().toLowerCase(Locale.ROOT);
    }
}
