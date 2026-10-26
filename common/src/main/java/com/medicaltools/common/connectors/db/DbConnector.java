package com.medicaltools.common.connectors.db;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

// хранилище номенклатуры; соединение (если оно есть) живёт внутри реализации
public interface DbConnector extends AutoCloseable {
    void initSchema();
    void saveAll(List<NomenclatureEntry> entries);
    List<NomenclatureEntry> findAll();
    List<NomenclatureEntry> findWithoutEmbedding();
    List<NomenclatureEntry> findWithEmbedding();
    void saveEmbedding(String code, float[] embedding);

    @Override
    void close();
}
