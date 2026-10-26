package com.medicaltools.common.config;

import java.util.Locale;
import java.util.function.UnaryOperator;

public record AppConfig(
        String dbProvider,
        String dbPath,
        String llmProvider,
        String embeddingProvider,
        String ollamaBaseUrl,
        String chatModel,
        String embedModel) {

    public static AppConfig fromEnv() {
        return from(System::getenv);
    }

    static AppConfig from(UnaryOperator<String> env) {
        return new AppConfig(
                provider(env, "DB_PROVIDER", "sqlite"),
                require(env, "DB_FILE_PATH"),
                provider(env, "LLM_PROVIDER", "ollama"),
                provider(env, "EMBEDDING_PROVIDER", "ollama"),
                orDefault(env, "OLLAMA_BASE_URL", "http://localhost:11434"),
                orDefault(env, "CHAT_MODEL", "phi4-mini"),
                orDefault(env, "EMBED_MODEL", "nomic-embed-text"));
    }

    public static String requireEnv(String name) {
        return require(System::getenv, name);
    }

    private static String require(UnaryOperator<String> env, String name) {
        String value = env.apply(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing required environment variable: " + name);
        }
        return value;
    }

    private static String orDefault(UnaryOperator<String> env, String name, String defaultValue) {
        String value = env.apply(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    private static String provider(UnaryOperator<String> env, String name, String defaultValue) {
        return orDefault(env, name, defaultValue).trim().toLowerCase(Locale.ROOT);
    }
}
