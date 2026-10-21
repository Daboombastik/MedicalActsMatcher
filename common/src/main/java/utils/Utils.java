package utils;

import constants.Constants;
import models.NomenclatureEntry;
import prompts.Prompts;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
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

    public static String jsonEscape(String s) {
        StringBuilder sb = new StringBuilder();
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"'  -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) {
                        // управляющие символы
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c); // включая «, », é, è и т.п. — они валидны в JSON как есть
                    }
                }
            }
        }
        sb.append('"');
        return sb.toString();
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

    public static byte[] toBytes(float[] vector) {
        ByteBuffer buf = ByteBuffer.allocate(vector.length * 4)
                .order(ByteOrder.LITTLE_ENDIAN);
        for (float v : vector) buf.putFloat(v);
        return buf.array();
    }

    public static float[] fromBytes(byte[] bytes) {
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        float[] vector = new float[bytes.length / 4];
        for (int i = 0; i < vector.length; i++) vector[i] = buf.getFloat();
        return vector;
    }

    public static double cosineSimilarity(float[] a, float[] b) {
        double dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot   += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    public static float[] parseEmbedding(String json) {
        // ищем "embeddings":[[...]]
        int start = json.indexOf("[[");
        int end = json.indexOf("]]");

        if (start == -1 || end == -1 || end < start) {
            System.err.println("Unexpected response format: " +
                    json.substring(0, Math.min(json.length(), 200)));
            return null;  // вернём null — обработаем ниже
        }

        String[] parts = json.substring(start + 2, end).split(",");
        float[] vector = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            vector[i] = Float.parseFloat(parts[i].trim());
        }
        return vector;
    }
}
