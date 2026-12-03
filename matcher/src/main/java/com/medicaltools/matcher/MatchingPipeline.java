package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

public record MatchingPipeline(CandidateRetriever retriever, Matcher matcher, int topK) {

    public List<NomenclatureEntry> match(String text) {
        List<NomenclatureEntry> candidates = retriever.retrieve(text, topK);
        return candidates.isEmpty() ? List.of() : matcher.match(text, candidates);
    }
}
