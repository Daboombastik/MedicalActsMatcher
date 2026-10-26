package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.text.Tokenizer;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public class TokenOverlapMatcher implements Matcher {

    @Override
    public Optional<NomenclatureEntry> match(String text, List<NomenclatureEntry> candidates) {
        Set<String> documentTokens = Tokenizer.tokenize(text);
        return candidates.stream()
                .map(entry -> Map.entry(entry, TokenOverlap.score(documentTokens, entry.name())))
                .filter(e -> e.getValue() >= TokenOverlap.MIN_OVERLAP)
                .max(Comparator.comparingDouble(Map.Entry::getValue))
                .map(Map.Entry::getKey);
    }
}
