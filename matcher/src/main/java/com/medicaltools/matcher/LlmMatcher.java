package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.prompt.Prompts;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

public record LlmMatcher(LlmConnector llm, Nomenclature nomenclature) implements Matcher {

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

    // первый код номенклатуры в ответе, который есть среди кандидатов; "AUCUN" или выдуманный код → empty
    // коды сравниваем в нормализованном виде: LLM может ответить "i25.1", а в базе "I251"
    Optional<NomenclatureEntry> parseAnswer(String answer, List<NomenclatureEntry> candidates) {
        Map<String, NomenclatureEntry> byCode = candidates.stream()
                .collect(Collectors.toMap(e -> Nomenclature.normalize(e.code()), Function.identity(), (a, b) -> a));
        return nomenclature.findCodes(answer)
                .map(byCode::get)
                .filter(e -> e != null)
                .findFirst();
    }
}
