package com.medicaltools.common.connectors.db;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;
import java.util.Map;

public interface NomenclatureDbConnector extends DbConnector<NomenclatureEntry> {
    // все номенклатуры сразу: EmbedMain считает эмбеддинги для всего, что ещё не посчитано
    List<NomenclatureEntry> findWithoutEmbedding();
    List<NomenclatureEntry> findWithEmbedding(Nomenclature nomenclature);
    void saveEmbedding(NomenclatureEntry entry, float[] embedding);

    // векторы синонимов: по вектору на синоним, в порядке entry.synonyms()
    List<NomenclatureEntry> findWithoutSynonymEmbeddings();
    void saveSynonymEmbeddings(NomenclatureEntry entry, List<float[]> embeddings);
    // код → векторы его синонимов (только записи, у которых они посчитаны)
    Map<String, List<float[]>> findSynonymEmbeddings(Nomenclature nomenclature);
}
