package com.medicaltools.common.connectors.db;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;
import java.util.Map;

public interface NomenclatureDbConnector extends DbConnector<NomenclatureEntry> {
    // импорт новой версии: коды, которых в ней больше нет, удаляются. Эмбеддинги номенклатуры тоже — нужен EmbedMain
    void replaceAll(Nomenclature nomenclature, List<NomenclatureEntry> entries);

    // все номенклатуры сразу: EmbedMain считает эмбеддинги для всего, что ещё не посчитано
    List<NomenclatureEntry> findWithoutEmbedding();
    List<NomenclatureEntry> findWithEmbedding(Nomenclature nomenclature);
    void saveEmbedding(NomenclatureEntry entry, float[] embedding);

    // векторы синонимов: по вектору на синоним, в порядке entry.synonyms()
    List<NomenclatureEntry> findWithoutSynonymEmbeddings();
    void saveSynonymEmbeddings(NomenclatureEntry entry, List<float[]> embeddings);
    // код → векторы его синонимов (только записи, у которых они посчитаны)
    Map<String, List<float[]>> findSynonymEmbeddings(Nomenclature nomenclature);

    // названия категорий (CIM-10: трёхзначные S00, I48 — в LIBCIM10MULTI их нет, берём из ClaML).
    // Отдельная таблица: в поиск они не идут, только заголовки групп кодов в вебе. Сохранение заменяет все категории
    // номенклатуры; нет таблицы или категорий — пустая карта
    void saveCategories(Nomenclature nomenclature, Map<String, String> names);
    Map<String, String> findCategories(Nomenclature nomenclature);
}
