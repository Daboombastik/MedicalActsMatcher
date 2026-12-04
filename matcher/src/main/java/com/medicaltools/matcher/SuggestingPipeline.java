package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.ArrayList;
import java.util.List;

// LLM выписывает проблемы из текста, по каждой поиск даёт perProblem кандидатов — их и показываем врачу, выбирает он.
// Модель кодов не выбирает: она уверенно выбирала опасно неверные (см. CodeChoice).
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
            List<NomenclatureEntry> candidates = retriever.retrieve(problem, perProblem);
            if (!candidates.isEmpty()) findings.add(new Finding(problem, candidates));
        }
        return findings;
    }
}
