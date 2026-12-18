package com.medicaltools.matcher.eval;

import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.matcher.CandidateRetriever;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// запоминает все коды, которые поиск отдал за документ: так видно, потерян код поиском или выбором LLM
final class RecordingRetriever implements CandidateRetriever {

    private final CandidateRetriever inner;
    private final Set<String> seen = new LinkedHashSet<>();

    RecordingRetriever(CandidateRetriever inner) {
        this.inner = inner;
    }

    @Override
    public List<NomenclatureEntry> retrieve(String text, int topK) {
        List<NomenclatureEntry> found = inner.retrieve(text, topK);
        found.forEach(e -> seen.add(e.code()));
        return found;
    }

    Set<String> takeSeen() {
        Set<String> copy = Set.copyOf(seen);
        seen.clear();
        return copy;
    }
}
