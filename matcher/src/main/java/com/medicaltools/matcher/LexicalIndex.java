package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

// поиск по словам (BM25) в названиях и синонимах: эмбеддинги bge-m3 на коротких фразах промахивались даже при точных
// словах ("Douleur généralisée" без R52.9, "Fibrillation atriale" без I48.9). Слова сравниваются без регистра и
// диакритики, по первым STEM буквам ("généralisée" ~ "généralisé"), служебные слова и сторона не считаются
public final class LexicalIndex {

    static final int STEM = 6;
    private static final double K1 = 1.2;
    private static final double B = 0.75;
    private static final Set<String> STOP_WORDS = Set.of(
            "a", "au", "aux", "avec", "d", "de", "des", "du", "en", "et", "l", "la", "le", "les", "ou", "par",
            "pour", "sans", "sur", "un", "une", "dans", "autre", "autres", "precis", "precision", "precisee",
            "precises", "non", "sai",
            // сторону CIM-10 почти не кодирует, а в названиях эти слова встречаются сотнями — только шум.
            // "bilatéral" остаётся: паховая грыжа K40 кодируется по-разному
            "droit", "droite", "gauche");

    private final List<NomenclatureEntry> entries = new ArrayList<>();
    private final List<Integer> lengths = new ArrayList<>();        // длина документа в словах
    private final Map<String, Map<Integer, Integer>> postings = new HashMap<>();   // слово → документ → частота
    private final double averageLength;

    public LexicalIndex(List<NomenclatureEntry> nomenclature) {
        long total = 0;
        for (NomenclatureEntry e : nomenclature) {
            int doc = entries.size();
            entries.add(e);
            List<String> words = tokens(e.name() + " " + String.join(" ", e.synonyms()));
            lengths.add(words.size());
            total += words.size();
            for (String w : words) postings.computeIfAbsent(w, k -> new HashMap<>()).merge(doc, 1, Integer::sum);
        }
        averageLength = entries.isEmpty() ? 0 : (double) total / entries.size();
    }

    // лучшие topK по BM25; записи без общих слов с запросом не возвращаются
    public List<NomenclatureEntry> search(String query, int topK) {
        Map<Integer, Double> scores = new HashMap<>();
        for (String w : Set.copyOf(tokens(query))) {
            Map<Integer, Integer> docs = postings.get(w);
            if (docs == null) continue;
            double idf = Math.log(1 + (entries.size() - docs.size() + 0.5) / (docs.size() + 0.5));
            docs.forEach((doc, tf) -> {
                double norm = K1 * (1 - B + B * lengths.get(doc) / averageLength);
                scores.merge(doc, idf * tf * (K1 + 1) / (tf + norm), Double::sum);
            });
        }
        return scores.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(topK)
                .map(e -> entries.get(e.getKey()))
                .toList();
    }

    // без регистра и диакритики: "Hématome" → "hematome"
    static String plain(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    // "Hématome orbito-temporal, droit" → [hemato, orbito, tempor]
    static List<String> tokens(String text) {
        return Arrays.stream(plain(text).split("[^a-z0-9]+"))
                .filter(w -> !w.isEmpty() && !STOP_WORDS.contains(w))
                .map(w -> w.length() > STEM ? w.substring(0, STEM) : w)
                .collect(Collectors.toList());
    }
}
