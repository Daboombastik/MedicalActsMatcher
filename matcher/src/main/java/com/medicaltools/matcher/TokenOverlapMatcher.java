package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.text.Tokenizer;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

// одно лучшее совпадение по пересечению токенов (0 или 1 элемент): режим без LLM, для CCAM
public class TokenOverlapMatcher implements Matcher {

    @Override
    public List<NomenclatureEntry> match(String text, List<NomenclatureEntry> candidates) {
        Set<String> documentTokens = Tokenizer.tokenize(text);
        return candidates.stream()
                .map(entry -> Map.entry(entry, TokenOverlap.score(documentTokens, entry.name())))
                .filter(e -> e.getValue() >= TokenOverlap.MIN_OVERLAP)
                .max(Comparator.comparingDouble(Map.Entry::getValue))
                .map(Map.Entry::getKey)
                .stream()
                .toList();
    }
}
