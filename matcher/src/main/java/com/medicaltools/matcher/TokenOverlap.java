package com.medicaltools.matcher;

import com.medicaltools.common.text.Tokenizer;

import java.util.Set;

// доля токенов названия акта, встречающихся в тексте документа
final class TokenOverlap {

    static final double MIN_OVERLAP = 0.3; // минимум 30% токенов названия должны встречаться в тексте

    private TokenOverlap() {}

    static double score(Set<String> documentTokens, String name) {
        Set<String> nameTokens = Tokenizer.tokenize(name);
        if (nameTokens.size() < 2) return 0; // минимум 2 содержательных слова в названии акта
        long common = nameTokens.stream().filter(documentTokens::contains).count();
        return (double) common / nameTokens.size();
    }
}
