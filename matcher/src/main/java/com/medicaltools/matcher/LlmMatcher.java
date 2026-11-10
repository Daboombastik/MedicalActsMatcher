package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.prompt.Prompts;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public record LlmMatcher(LlmConnector llm) implements Matcher {

    private static final Pattern CCAM_CODE = Pattern.compile("\\b[A-Z]{4}\\d{3}\\b");

    @Override
    public Optional<NomenclatureEntry> match(String text, List<NomenclatureEntry> candidates) {
        String answer = llm.complete(buildPrompt(text, candidates));
        System.out.println("RAW RESPONSE: " + answer);
        return parseAnswer(answer, candidates);
    }

    static String buildPrompt(String text, List<NomenclatureEntry> candidates) {
        String list = candidates.stream()
                .map(e -> e.code() + "|" + e.name())
                .collect(Collectors.joining("\n"));
        return Prompts.DEFAULT.formatted(text, list);
    }

    // первый код CCAM в ответе, который есть среди кандидатов; "AUCUN" или выдуманный код → empty
    static Optional<NomenclatureEntry> parseAnswer(String answer, List<NomenclatureEntry> candidates) {
        Map<String, NomenclatureEntry> byCode = candidates.stream()
                .collect(Collectors.toMap(NomenclatureEntry::code, Function.identity(), (a, b) -> a));
        return CCAM_CODE.matcher(answer).results()
                .map(r -> byCode.get(r.group()))
                .filter(e -> e != null)
                .findFirst();
    }
}
