package com.medicaltools.matcher;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// где в тексте врача фраза, из которой LLM выписала проблему (левая часть "фраза | термин").
// Дословно она встречается не всегда: модель исправляет акценты ("hematome" → "hématome"), окончания, видит текст
// уже после словаря ("FA" → "fibrillation auriculaire"). Поэтому ищем кусок текста, где сходится больше всего слов
// фразы (по первым STEM буквам, без регистра и диакритики). Совпало меньше половины слов — считаем, что фразы в тексте
// нет: врачу это знак, что проблема может быть выдумана
public final class SourceLocator {

    static final int STEM = 5;
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");

    // [start, end) в тексте
    public record Span(int start, int end) {}

    private record Word(String key, int start, int end) {}

    private SourceLocator() {}

    public static Optional<Span> locate(String text, String phrase) {
        if (text == null || phrase == null) return Optional.empty();
        Set<String> wanted = new HashSet<>();
        for (Word w : words(phrase)) wanted.add(w.key());
        if (wanted.isEmpty()) return Optional.empty();
        List<Word> words = words(text);
        // окно не длиннее двух длин фразы: слова фразы, разбросанные по всему тексту, — не она
        int maxWindow = 2 * wanted.size() + 2;
        int needed = (wanted.size() + 1) / 2;

        Span best = null;
        double bestScore = 0;
        for (int i = 0; i < words.size(); i++) {
            if (!wanted.contains(words.get(i).key())) continue;
            Set<String> matched = new HashSet<>();
            for (int j = i; j < words.size() && j < i + maxWindow; j++) {
                if (!wanted.contains(words.get(j).key())) continue;
                matched.add(words.get(j).key());
                if (matched.size() < needed) continue;
                // больше совпавших слов — лучше; при равенстве — окно короче
                double score = matched.size() - 0.01 * (j - i + 1);
                if (score > bestScore) {
                    bestScore = score;
                    best = new Span(words.get(i).start(), words.get(j).end());
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private static List<Word> words(String text) {
        List<Word> words = new ArrayList<>();
        Matcher m = WORD.matcher(text);
        while (m.find()) {
            String plain = Normalizer.normalize(m.group(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                    .toLowerCase(Locale.ROOT);
            // однобуквенные и служебные короткие слова (de, la, un) почти везде — по ним место не найти
            if (plain.length() < 3 && !plain.chars().allMatch(Character::isDigit)) continue;
            words.add(new Word(plain.length() > STEM ? plain.substring(0, STEM) : plain, m.start(), m.end()));
        }
        return words;
    }
}
