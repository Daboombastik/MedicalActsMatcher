package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// сначала LLM выписывает короткими фразами, что искать (диагнозы для CIM-10, акты для CCAM),
// потом по каждой фразе ищем кандидатов отдельно и объединяем.
// Эмбеддинг всего документа плохо похож на короткие libellés: нужные коды не попадают в topK
// (bge-m3 на длинном тексте особенно). Сколько фраз — решает модель; если она ничего не выписала,
// ищем по всему тексту, как раньше
public class ExtractingRetriever implements CandidateRetriever {

    private final ItemExtractor extractor;
    private final CandidateRetriever inner;
    private final int perItemTopK;

    public ExtractingRetriever(ItemExtractor extractor, CandidateRetriever inner, int perItemTopK) {
        this.extractor = extractor;
        this.inner = inner;
        this.perItemTopK = perItemTopK;
    }

    @Override
    public List<NomenclatureEntry> retrieve(String text, int topK) {
        List<String> items = extractor.extract(text);
        if (items.isEmpty()) {
            return inner.retrieve(text, topK);
        }

        List<List<NomenclatureEntry>> perItem = new ArrayList<>();
        for (String item : items) {
            perItem.add(inner.retrieve(item, perItemTopK));
        }
        return interleave(perItem, topK);
    }

    // по кругу: первые кандидаты всех диагнозов, потом вторые и т.д., без повторов по коду.
    // Так у второстепенной фразы (диагноза, акта) лучшие кандидаты не вытесняются хвостом списка главного
    static List<NomenclatureEntry> interleave(List<List<NomenclatureEntry>> lists, int topK) {
        Map<String, NomenclatureEntry> merged = new LinkedHashMap<>();
        int longest = lists.stream().mapToInt(List::size).max().orElse(0);
        for (int rank = 0; rank < longest && merged.size() < topK; rank++) {
            for (List<NomenclatureEntry> list : lists) {
                if (rank < list.size() && merged.size() < topK) {
                    merged.putIfAbsent(list.get(rank).code(), list.get(rank));
                }
            }
        }
        return List.copyOf(merged.values());
    }
}
