package com.medicaltools.common.text;

import java.util.Arrays;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class Tokenizer {

    private static final Pattern NON_LETTERS = Pattern.compile("[^\\p{L}]+");

    public static final Set<String> STOP_WORDS = Set.of(
        "d", "de", "du", "des",
        "le", "la", "les", "l",
        "un", "une",
        "par", "avec", "sans",
        "en", "et", "ou",
        "au", "aux", "sur",
        "à", "a", "'"
    );

    private Tokenizer() {}

    // нормализация текста в набор содержательных слов
    public static Set<String> tokenize(String text) {
        return Arrays.stream(NON_LETTERS.split(text.toLowerCase()))
            .filter(s -> !s.isEmpty())
            .filter(s -> !STOP_WORDS.contains(s))
            .collect(Collectors.toSet());
    }
}
