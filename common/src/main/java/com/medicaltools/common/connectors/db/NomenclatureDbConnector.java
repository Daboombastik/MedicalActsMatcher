package com.medicaltools.common.connectors.db;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

public interface NomenclatureDbConnector extends DbConnector<NomenclatureEntry> {
    List<NomenclatureEntry> findWithoutEmbedding();
    List<NomenclatureEntry> findWithEmbedding();
    void saveEmbedding(String code, float[] embedding);
}
