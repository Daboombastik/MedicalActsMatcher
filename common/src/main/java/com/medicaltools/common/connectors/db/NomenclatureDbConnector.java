package com.medicaltools.common.connectors.db;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

public interface NomenclatureDbConnector extends DbConnector<NomenclatureEntry> {
    // все номенклатуры сразу: EmbedMain считает эмбеддинги для всего, что ещё не посчитано
    List<NomenclatureEntry> findWithoutEmbedding();
    List<NomenclatureEntry> findWithEmbedding(Nomenclature nomenclature);
    void saveEmbedding(NomenclatureEntry entry, float[] embedding);
}
