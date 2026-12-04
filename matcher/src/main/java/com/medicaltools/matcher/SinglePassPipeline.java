package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

// один проход: кандидаты на весь текст → один запрос к matcher'у за всеми кодами
public record SinglePassPipeline(CandidateRetriever retriever, Matcher matcher, int topK) implements MatchingPipeline {

    @Override
    public List<NomenclatureEntry> match(String text) {
        List<NomenclatureEntry> candidates = retriever.retrieve(text, topK);
        return candidates.isEmpty() ? List.of() : matcher.match(text, candidates);
    }
}
