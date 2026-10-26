package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;
import java.util.Optional;

public record MatchingPipeline(CandidateRetriever retriever, Matcher matcher, int topK) {

    public Optional<NomenclatureEntry> match(String text) {
        List<NomenclatureEntry> candidates = retriever.retrieve(text, topK);
        return candidates.isEmpty() ? Optional.empty() : matcher.match(text, candidates);
    }
}
