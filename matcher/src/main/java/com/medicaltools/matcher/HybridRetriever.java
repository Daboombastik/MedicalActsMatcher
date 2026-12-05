package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// поиск по смыслу (эмбеддинги) + по словам (BM25), списки объединяются по взаимным рангам (RRF):
// score = Σ 1 / (RRF_K + место). Эмбеддинги находят перефразировки, слова — точные термины, которые эмбеддинги теряли
public class HybridRetriever implements CandidateRetriever {

    static final int RRF_K = 60;
    static final int POOL = 100;   // сколько брать из каждого списка перед объединением

    private final CandidateRetriever semantic;
    private final LexicalIndex lexical;

    public HybridRetriever(CandidateRetriever semantic, LexicalIndex lexical) {
        this.semantic = semantic;
        this.lexical = lexical;
    }

    @Override
    public List<NomenclatureEntry> retrieve(String text, int topK) {
        return fuse(List.of(semantic.retrieve(text, POOL), lexical.search(text, POOL)), topK);
    }

    static List<NomenclatureEntry> fuse(List<List<NomenclatureEntry>> rankings, int topK) {
        Map<String, Double> scores = new HashMap<>();
        Map<String, NomenclatureEntry> byCode = new LinkedHashMap<>();
        for (List<NomenclatureEntry> ranking : rankings) {
            for (int rank = 0; rank < ranking.size(); rank++) {
                NomenclatureEntry e = ranking.get(rank);
                scores.merge(e.code(), 1.0 / (RRF_K + rank + 1), Double::sum);
                byCode.putIfAbsent(e.code(), e);
            }
        }
        // при равенстве — порядок первого появления (сначала смысловой список)
        return byCode.values().stream()
                .sorted((a, b) -> Double.compare(scores.get(b.code()), scores.get(a.code())))
                .limit(topK)
                .map(e -> new NomenclatureEntry(e.nomenclature(), e.code(), e.name(), e.synonyms(), null))
                .toList();
    }
}
