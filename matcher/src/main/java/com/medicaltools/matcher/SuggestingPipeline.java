package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.ArrayList;
import java.util.List;

// LLM выписывает проблемы из текста, по каждой поиск даёт perProblem кандидатов — их и показываем врачу, выбирает он.
// Модель кодов не выбирает: она уверенно выбирала опасно неверные (см. CodeChoice).
// Строка извлечения "проблема как в тексте | интитулé для поиска" (Prompts.CIM10_PROBLEMS): врач видит первую часть,
// ищем по второй — по словам врача поиск промахивался. Без "|" ищем по самой строке.
// Ничего не выписано — кандидаты по всему тексту, без привязки к проблеме
public class SuggestingPipeline implements MatchingPipeline {

    private final ItemExtractor extractor;
    private final CandidateRetriever retriever;
    private final int perProblem;

    public SuggestingPipeline(ItemExtractor extractor, CandidateRetriever retriever, int perProblem) {
        this.extractor = extractor;
        this.retriever = retriever;
        this.perProblem = perProblem;
    }

    // строка извлечения, разобранная на то, что видит врач, и то, по чему ищем
    record Problem(String shown, String query) {

        static Problem parse(String line) {
            int bar = line.indexOf('|');
            if (bar < 0) return new Problem(line.strip(), line.strip());
            String shown = line.substring(0, bar).strip();
            String query = line.substring(bar + 1).strip();
            // qwen пишет "patient sous eliquis pour une FA | AUCUN": искать по слову AUCUN бессмысленно
            if (query.toUpperCase(java.util.Locale.ROOT).startsWith("AUCUN")) query = "";
            if (shown.isEmpty()) shown = query;
            if (query.isEmpty()) query = shown;
            return new Problem(shown, query);
        }
    }

    @Override
    public List<Finding> match(String text) {
        List<String> lines = extractor.extract(text);
        if (lines.isEmpty()) {
            List<NomenclatureEntry> candidates = retriever.retrieve(text, perProblem);
            return candidates.isEmpty() ? List.of() : List.of(new Finding(null, candidates));
        }
        // у каждой проблемы полный список: один код может подходить к двум проблемам, врачу так понятнее
        List<Finding> findings = new ArrayList<>();
        for (String line : lines) {
            Problem problem = Problem.parse(line);
            if (problem.shown().isEmpty()) continue;
            List<NomenclatureEntry> candidates = retriever.retrieve(problem.query(), perProblem);
            if (!candidates.isEmpty()) findings.add(new Finding(problem.shown(), candidates));
        }
        return findings;
    }
}
