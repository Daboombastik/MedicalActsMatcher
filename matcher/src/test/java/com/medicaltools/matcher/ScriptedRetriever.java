package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// поиск-заглушка: на каждый запрос — свой заранее заданный список; запоминает запросы
final class ScriptedRetriever implements CandidateRetriever {
    final Map<String, List<NomenclatureEntry>> byQuery;
    final List<String> queries = new ArrayList<>();

    ScriptedRetriever(Map<String, List<NomenclatureEntry>> byQuery) {
        this.byQuery = byQuery;
    }

    @Override
    public List<NomenclatureEntry> retrieve(String text, int topK) {
        queries.add(text);
        return byQuery.getOrDefault(text, List.of()).stream().limit(topK).toList();
    }
}
