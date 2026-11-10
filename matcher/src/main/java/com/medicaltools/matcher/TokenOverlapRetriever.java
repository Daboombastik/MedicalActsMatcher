package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.text.Tokenizer;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class TokenOverlapRetriever implements CandidateRetriever {

    private final List<NomenclatureEntry> nomenclature;

    public TokenOverlapRetriever(List<NomenclatureEntry> nomenclature) {
        this.nomenclature = nomenclature;
    }

    @Override
    public List<NomenclatureEntry> retrieve(String text, int topK) {
        Set<String> documentTokens = Tokenizer.tokenize(text);
        return nomenclature.stream()
                .map(entry -> Map.entry(entry, TokenOverlap.score(documentTokens, entry.name())))
                .filter(e -> e.getValue() >= TokenOverlap.MIN_OVERLAP)
                .sorted(Map.Entry.<NomenclatureEntry, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(topK)
                .map(Map.Entry::getKey)
                .toList();
    }
}
