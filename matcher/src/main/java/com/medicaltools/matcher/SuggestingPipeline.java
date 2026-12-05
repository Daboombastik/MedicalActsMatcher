package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.NomenclatureEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// LLM выписывает проблемы из текста, по каждой поиск даёт perProblem кандидатов — их и показываем врачу, выбирает он.
// Модель кодов не выбирает: она уверенно выбирала опасно неверные (см. CodeChoice).
// Перед поиском LLM переформулирует проблему в терминологию классификации (rewritePrompt): по словам врача bge-m3
// искала по созвучию. Врач видит исходную фразу. Ничего не выписано — кандидаты по всему тексту, без привязки к проблеме
public class SuggestingPipeline implements MatchingPipeline {

    private final ItemExtractor extractor;
    private final CandidateRetriever retriever;
    private final int perProblem;
    private final LlmConnector llm;          // null — без переформулировки
    private final String rewritePrompt;      // два %s: текст документа, проблема

    public SuggestingPipeline(ItemExtractor extractor, CandidateRetriever retriever, int perProblem) {
        this(extractor, retriever, perProblem, null, null);
    }

    public SuggestingPipeline(ItemExtractor extractor, CandidateRetriever retriever, int perProblem,
                              LlmConnector llm, String rewritePrompt) {
        this.extractor = extractor;
        this.retriever = retriever;
        this.perProblem = perProblem;
        this.llm = llm;
        this.rewritePrompt = rewritePrompt;
    }

    @Override
    public List<Finding> match(String text) {
        List<String> problems = extractor.extract(text);
        if (problems.isEmpty()) {
            List<NomenclatureEntry> candidates = retriever.retrieve(text, perProblem);
            return candidates.isEmpty() ? List.of() : List.of(new Finding(null, candidates));
        }
        // у каждой проблемы полный список: один код может подходить к двум проблемам, врачу так понятнее
        List<Finding> findings = new ArrayList<>();
        for (String problem : problems) {
            List<NomenclatureEntry> candidates = retriever.retrieve(searchQuery(text, problem), perProblem);
            if (!candidates.isEmpty()) findings.add(new Finding(problem, candidates));
        }
        return findings;
    }

    private String searchQuery(String text, String problem) {
        if (llm == null) return problem;
        String query = parseRewrite(llm.complete(rewritePrompt.formatted(text, problem)), problem);
        System.out.println("REWRITE: " + problem + " -> " + query);
        return query;
    }

    // первая непустая строка ответа; пусто или AUCUN — ищем по исходной фразе
    static String parseRewrite(String answer, String problem) {
        return answer.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .findFirst()
                .filter(line -> !line.toUpperCase(Locale.ROOT).startsWith("AUCUN"))
                .orElse(problem);
    }
}
