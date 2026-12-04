package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

// один проход: кандидаты на весь текст → один запрос к matcher'у за всеми кодами; без группировки по проблемам
public record SinglePassPipeline(CandidateRetriever retriever, Matcher matcher, int topK) implements MatchingPipeline {

    @Override
    public List<Finding> match(String text) {
        List<NomenclatureEntry> candidates = retriever.retrieve(text, topK);
        if (candidates.isEmpty()) return List.of();
        List<NomenclatureEntry> codes = matcher.match(text, candidates);
        return codes.isEmpty() ? List.of() : List.of(new Finding(null, codes));
    }
}
