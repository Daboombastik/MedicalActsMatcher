package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.prompt.Prompts;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

public record LlmMatcher(LlmConnector llm, Nomenclature nomenclature) implements Matcher {

    @Override
    public List<NomenclatureEntry> match(String text, List<NomenclatureEntry> candidates) {
        String answer = llm.complete(buildPrompt(text, candidates));
        return parseAnswer(answer, candidates);
    }

    String buildPrompt(String text, List<NomenclatureEntry> candidates) {
        String list = candidates.stream()
                .map(e -> e.code() + "|" + e.name())
                .collect(Collectors.joining("\n"));
        return Prompts.forNomenclature(nomenclature).formatted(text, list);
    }

    // коды номенклатуры из ответа, которые есть среди кандидатов, в порядке ответа, без повторов, не больше maxCodes;
    // "AUCUN" или выдуманные коды → пустой список
    // коды сравниваем в нормализованном виде: LLM может ответить "i25.1", а в базе "I251"
    List<NomenclatureEntry> parseAnswer(String answer, List<NomenclatureEntry> candidates) {
        Map<String, NomenclatureEntry> byCode = candidates.stream()
                .collect(Collectors.toMap(e -> Nomenclature.normalize(e.code()), Function.identity(), (a, b) -> a));
        return nomenclature.findCodes(answer)
                .map(byCode::get)
                .filter(Objects::nonNull)
                .distinct()
                .limit(nomenclature.maxCodes())
                .toList();
    }
}
