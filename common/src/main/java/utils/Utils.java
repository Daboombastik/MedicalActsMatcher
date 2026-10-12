package utils;

import constants.Constants;
import models.NomenclatureEntry;
import prompts.Prompts;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public class Utils {

    //Функции, общие для parser и matcher:
    //tokenize(String) -> Set<String> (нормализация текста в набор слов).
    //record NomenclatureEntry(code, name).
    //Интерфейс ActMatcher с методом findMatch(text, список номенклатуры) -> Optional<NomenclatureEntry> — чтобы rule-based и LLM-версии были взаимозаменяемы.
    //Вспомогательный класс для подключения к SQLite через JDBC.
    //
    public static Set<String> tokenize(final String text) {
        final var regexp = "[^\\p{L}]+";
        final var tokens = Arrays.stream(text.toLowerCase().split(regexp))
            .filter(s -> !s.isEmpty())
            .filter(s -> !Constants.STOP_WORDS.contains(s))
            .toList();
        return new HashSet<>(tokens);
    }

    public static void exportToCsv(
        final List<NomenclatureEntry> entries,
        final String outputPath
    ) throws IOException {
        try (
            PrintWriter writer = new PrintWriter(
                new FileWriter(outputPath, StandardCharsets.UTF_8)
            )
        ) {
            writer.print('\uFEFF'); // BOM — чтобы Excel корректно распознал UTF-8
            writer.println("Code;Nom");
            entries
                .stream()
                .sorted(Comparator.comparing(NomenclatureEntry::code))
                .forEach(e ->
                    writer.println(e.code() + ";" + csvEscape(e.name()))
                );
        }
    }

    private static String csvEscape(final String field) {
        // оборачиваем в кавычки и удваиваем внутренние кавычки —
        // стандартное CSV-экранирование, нужно, раз в названиях
        // актов сплошь и рядом встречаются запятые (это мы уже видели)
        return "\"" + field.replace("\"", "\"\"") + "\"";
    }

    public static String requireEnv(final String name) {
        final String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            System.err.println(
                "Missing required environment variable: " + name
            );
            System.exit(1);
        }
        return value;
    }

    public static String prepareBodyFromPrompt(
        final String text,
        final List<NomenclatureEntry> nomenclature
    ) {
        final String candidates = nomenclature
            .stream()
            .map(e -> e.code() + "|" + e.name())
            .collect(Collectors.joining("\n"));
        final String prompt = Prompts.DEFAULT.formatted(text, candidates);
        return """
        {
          "model": "phi4-mini",
          "stream": false,
          "options": {"temperature": 0},
          "messages": [{"role": "user", "content": %s}]
        }
        """.formatted(jsonEscape(prompt));
    }

    private static String jsonEscape(final String s) {
        return "\"" + s
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
            .replace("%", "%%")   // <-- добавить эту строку
            + "\"";
    }

    public static Optional<NomenclatureEntry> parseResponse(
        final String json,
        final List<NomenclatureEntry> nomenclature
    ) {
        // ищем "content":"DDPF002" в JSON-ответе Ollama
        final int idx = json.indexOf("\"content\":\"");
        if (idx == -1) return Optional.empty();
        final int start = idx + 11;
        final int end = json.indexOf("\"", start);
        if (end == -1) return Optional.empty();
        final String code = json.substring(start, end).trim();
        if (code.equals("AUCUN")) return Optional.empty();
        return nomenclature
            .stream()
            .filter(e -> e.code().equals(code))
            .findFirst();
    }
}
