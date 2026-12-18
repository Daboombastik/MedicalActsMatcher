package com.medicaltools.web.handlers;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

// журнал правок врача в списке проблем: "предложено → исправлено", TSV. В словарь (dictionnaire.tsv) сам не попадает —
// человек просматривает журнал и переносит удачные пары: одна ошибочная правка не должна портить результат всем.
// Строка: время <TAB> предложено <TAB> исправлено; пустое поле — строку удалили / дописали.
// Строки проблем короткие, но это всё же медицинские данные: файл не в git, хранится только на сервере
public final class CorrectionLog {

    private static final Logger log = LoggerFactory.getLogger(CorrectionLog.class);

    private final Path file;

    public CorrectionLog(Path file) {
        this.file = file;
    }

    // пары: убранные строки предложения и новые строки врача, по порядку; лишние — с пустой парой
    static List<String[]> corrections(List<String> proposed, List<String> problems) {
        List<String> removed = new ArrayList<>(proposed.stream().map(String::strip).filter(p -> !p.isEmpty()).toList());
        List<String> added = new ArrayList<>(problems.stream().map(String::strip).filter(p -> !p.isEmpty()).toList());
        List<String> kept = List.copyOf(removed);
        removed.removeAll(added);
        added.removeAll(kept);
        List<String[]> pairs = new ArrayList<>();
        for (int i = 0; i < Math.max(removed.size(), added.size()); i++) {
            pairs.add(new String[]{i < removed.size() ? removed.get(i) : "", i < added.size() ? added.get(i) : ""});
        }
        return pairs;
    }

    public void record(List<String> proposed, List<String> problems) {
        if (proposed == null || proposed.isEmpty()) return;
        List<String[]> pairs = corrections(proposed, problems);
        if (pairs.isEmpty()) return;
        String now = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
        StringBuilder lines = new StringBuilder();
        for (String[] pair : pairs) {
            lines.append(now).append('\t').append(clean(pair[0])).append('\t').append(clean(pair[1])).append('\n');
        }
        // не удалось записать — поиск всё равно отдаём, журнал вторичен
        synchronized (this) {
            try {
                Files.writeString(file, lines, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                log.info("Recorded {} problem correction(s)", pairs.size());
            } catch (IOException e) {
                log.warn("Cannot write corrections to {}: {}", file, e.getMessage());
            }
        }
    }

    private static String clean(String s) {
        return s.replaceAll("[\\t\\r\\n]+", " ");
    }
}
