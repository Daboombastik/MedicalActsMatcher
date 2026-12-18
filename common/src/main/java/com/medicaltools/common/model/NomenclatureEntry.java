package com.medicaltools.common.model;

import java.util.List;

// synonyms — дополнительные формулировки того же кода (для CIM-10 — термины inclusion из ClaML).
// В эмбеддинг не входят: склеенный с синонимами текст размывает вектор (I25.1 по "Maladie coronarienne
// ischémique" падал с 12-го места на 1126-е). Их показывают LLM рядом с названием кандидата
public record NomenclatureEntry(Nomenclature nomenclature, String code, String name,
                                List<String> synonyms, float[] embedding) {

    public NomenclatureEntry {
        synonyms = synonyms == null ? List.of() : List.copyOf(synonyms);
    }

    // большинство записей синонимов не имеют (CCAM, CIM-10 без ClaML)
    public NomenclatureEntry(Nomenclature nomenclature, String code, String name, float[] embedding) {
        this(nomenclature, code, name, List.of(), embedding);
    }

    // для результатов поиска: вектор дальше не нужен
    public NomenclatureEntry withoutEmbedding() {
        return new NomenclatureEntry(nomenclature, code, name, synonyms, null);
    }
}
