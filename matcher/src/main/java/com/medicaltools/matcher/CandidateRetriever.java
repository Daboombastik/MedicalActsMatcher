package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

// быстрый отбор topK кандидатов из всей номенклатуры
public interface CandidateRetriever {
    List<NomenclatureEntry> retrieve(String text, int topK);
}
