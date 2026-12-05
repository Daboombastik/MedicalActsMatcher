package com.medicaltools.common.config;

import com.medicaltools.common.model.Nomenclature;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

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
    public String docPath()           { return orDefault("DOC_FILE_PATH", "./resources/acts/document");}
    public String dbProvider()        { return provider("DB_PROVIDER", "sqlite"); }
    public String llmProvider()       { return provider("LLM_PROVIDER", "ollama"); }
    public String embeddingProvider() { return provider("EMBEDDING_PROVIDER", "ollama"); }
    public String ollamaBaseUrl()     { return orDefault("OLLAMA_BASE_URL", "http://localhost:11434"); }
    // Mistral, французская: лучше переводит слова врача на язык классификации ("FA" → fibrillation atriale; qwen3 4B
    // писала "AUCUN" или "fracture"), без опасных кандидатов на eval; цена — ~37 с на документ против ~10 у qwen3 4B.
    // phi4-mini плохо выполняла инструкции (описывала поражение вместо болезни, выдумывала диагнозы)
    public String chatModel()         { return orDefault("CHAT_MODEL", "ministral-3:8b"); }
    // многоязычная: nomic-embed-text искала во французском по совпадению слов, а не по смыслу.
    // Сменили модель — пересчитать все эмбеддинги (EmbedMain): запрос и база должны быть одной модели
    public String embedModel()        { return orDefault("EMBED_MODEL", "bge-m3"); }
    public String serverPort()        { return orDefault("SERVER_PORT", "7070"); }
    // кто выбирает коды CIM-10: doctor (кандидаты по каждой проблеме) или llm (модель выбирает сама), см. CodeChoice
    public String cim10CodeChoice()   { return orDefault("CIM10_CODE_CHOICE", "doctor"); }
    // размеченные документы для EvalMain: <dir>/cim10/*.txt + *.expected, <dir>/ccam/…; не в git (медицинские тексты)
    public String evalDir()           { return orDefault("EVAL_DIR", "./eval"); }
    // сколько ждать установки соединения: Ollama не запущена / недоступна по сети
    public Duration ollamaConnectTimeout() { return positiveSeconds("OLLAMA_CONNECT_TIMEOUT_SECONDS", 3); }
    // сколько ждать ответа целиком: LLM на CPU думает долго, первый запрос ещё и грузит модель.
    // Должно быть меньше TIMEOUT_MS во фронте (180 с), чтобы пользователь увидел ответ сервера
    public Duration ollamaRequestTimeout() { return positiveSeconds("OLLAMA_REQUEST_TIMEOUT_SECONDS", 120); }

    // файл номенклатуры для ImportMain; empty — файл не задан, номенклатура не импортируется.
    // CCAM: CCAM_FILE_PATH, старое имя ACTS_FILE_PATH, иначе файл из репозитория.
    // CIM-10: только CIM10_FILE_PATH — файл не в git (лицензия ANS), без него CIM-10 просто пропускаем
    public Optional<String> nomenclaturePath(Nomenclature nomenclature) {
        return switch (nomenclature) {
            case CCAM -> Optional.of(orDefault("CCAM_FILE_PATH",
                    orDefault("ACTS_FILE_PATH", "./resources/acts/CCAM_V84_VF.xls")));
            case CIM10 -> optional("CIM10_FILE_PATH");
        };
    }

    // ClaML CIM-10 FR (тот же архив ANS): inclusion → синонимы для поиска. Необязателен: без него CIM-10
    // импортируется только с libellés
    public Optional<String> cim10ClamlPath() { return optional("CIM10_CLAML_PATH"); }
    // словарь "как пишет врач → как в CIM-10"; не задан — встроенный (matcher/src/main/resources/cim10/dictionnaire.tsv)
    public Optional<String> cim10DictionaryPath() { return optional("CIM10_DICTIONARY_PATH"); }
    // журнал правок врача в списке проблем (web, CorrectionLog): из него пополняют словарь вручную
    public String cim10CorrectionsPath() { return orDefault("CIM10_CORRECTIONS_PATH", "./corrections-cim10.tsv"); }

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

    private Optional<String> optional(String name) {
        String value = env.get(name);
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(value);
    }

    private String orDefault(String name, String defaultValue) {
        String value = env.get(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }

    // кривое значение — ошибка с именем переменной, а не голый NumberFormatException;
    // 0 и отрицательные отсекаем сразу: HttpRequest.timeout(...) упал бы на них только на первом запросе
    private Duration positiveSeconds(String name, long defaultSeconds) {
        String value = orDefault(name, String.valueOf(defaultSeconds)).trim();
        long seconds;
        try {
            seconds = Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException(name + " must be a whole number of seconds, got: '" + value + "'");
        }
        if (seconds <= 0) {
            throw new IllegalStateException(name + " must be positive, got: " + seconds);
        }
        return Duration.ofSeconds(seconds);
    }

    private String provider(String name, String defaultValue) {
        return orDefault(name, defaultValue).trim().toLowerCase(Locale.ROOT);
    }
}
