package com.medicaltools.matcher.eval;

import com.medicaltools.common.model.Nomenclature;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// размеченный документ: <имя>.txt (текст) + <имя>.expected (эталон) в папке eval/<номенклатура>/.
// Формат .expected, по строке на ожидаемый код:
//   # комментарий
//   S00.1                   первая строка — главный код (DP для CIM-10, сам акт для CCAM)
//   E11.20 | E11.70         группа: засчитывается любой из кодов
//   !S06                    запрещено: код с таким началом — опасная ошибка (выдуманная лишняя тяжесть)
// Коды можно писать с точкой и в любом регистре; после кода допустим комментарий через #
public record EvalCase(String name, Nomenclature nomenclature, String text,
                       List<Set<String>> expected, List<String> forbidden) {

    public EvalCase {
        expected = expected.stream().map(Set::copyOf).toList();
        forbidden = List.copyOf(forbidden);
    }

    public static EvalCase load(Path textFile, Nomenclature nomenclature) {
        String fileName = textFile.getFileName().toString();
        String name = fileName.substring(0, fileName.length() - ".txt".length());
        Path expectedFile = textFile.resolveSibling(name + ".expected");
        try {
            return parse(name, nomenclature, Files.readString(textFile, StandardCharsets.UTF_8),
                    Files.readString(expectedFile, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read eval case " + textFile + " / " + expectedFile, e);
        }
    }

    static EvalCase parse(String name, Nomenclature nomenclature, String text, String expectedFile) {
        List<Set<String>> expected = new ArrayList<>();
        List<String> forbidden = new ArrayList<>();
        for (String raw : expectedFile.lines().toList()) {
            String line = raw.replaceFirst("#.*", "").strip();
            if (line.isEmpty()) continue;
            if (line.startsWith("!")) {
                forbidden.add(Nomenclature.normalize(line.substring(1).strip()));
                continue;
            }
            Set<String> group = new LinkedHashSet<>();
            Arrays.stream(line.split("\\|")).map(String::strip).filter(s -> !s.isEmpty())
                    .map(Nomenclature::normalize).forEach(group::add);
            for (String code : group) {
                if (!nomenclature.isCode(code)) {
                    throw new IllegalArgumentException(name + ".expected: not a " + nomenclature + " code: " + code);
                }
            }
            expected.add(group);
        }
        if (expected.isEmpty()) throw new IllegalArgumentException(name + ".expected: no expected codes");
        return new EvalCase(name, nomenclature, text, expected, forbidden);
    }

    // returned — коды ответа по порядку; candidates — все коды, которые поиск показал LLM за этот документ
    public CaseResult score(List<String> returned, Set<String> candidates, long millis) {
        List<String> codes = returned.stream().map(Nomenclature::normalize).toList();
        Set<String> seen = Set.copyOf(candidates.stream().map(Nomenclature::normalize).toList());

        List<Set<String>> found = new ArrayList<>();
        List<Set<String>> notChosen = new ArrayList<>();     // был среди кандидатов, LLM не выбрала
        List<Set<String>> notRetrieved = new ArrayList<>();  // до LLM не дошёл: не выписан или не найден поиском
        for (Set<String> group : expected) {
            if (codes.stream().anyMatch(group::contains)) found.add(group);
            else if (seen.stream().anyMatch(group::contains)) notChosen.add(group);
            else notRetrieved.add(group);
        }
        List<String> extra = codes.stream()
                .filter(code -> expected.stream().noneMatch(group -> group.contains(code)))
                .toList();
        List<String> forbiddenHits = codes.stream()
                .filter(code -> forbidden.stream().anyMatch(code::startsWith))
                .toList();
        boolean mainOk = !codes.isEmpty() && expected.getFirst().contains(codes.getFirst());
        return new CaseResult(name, codes, found, notChosen, notRetrieved, extra, forbiddenHits, mainOk, millis);
    }

    public record CaseResult(String name, List<String> returned, List<Set<String>> found,
                             List<Set<String>> notChosen, List<Set<String>> notRetrieved,
                             List<String> extra, List<String> forbiddenHits, boolean mainOk, long millis) {

        public int expectedCount() {
            return found.size() + notChosen.size() + notRetrieved.size();
        }
    }
}
