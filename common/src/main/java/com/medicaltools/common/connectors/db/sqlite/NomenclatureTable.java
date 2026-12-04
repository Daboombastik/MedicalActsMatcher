package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.vector.Vectors;

import java.util.List;

// схема и мапперы таблицы nomenclature; в одной таблице живут все номенклатуры (CCAM, CIM-10)
final class NomenclatureTable {

    // INSERT OR REPLACE затирает уже посчитанный эмбеддинг — после импорта нужно перезапустить EmbedMain.
    // Схема менялась (synonyms, synonym_embeddings): CREATE TABLE IF NOT EXISTS старую таблицу не обновит —
    // DB пересоздать или ALTER TABLE nomenclature ADD COLUMN …
    static final SqliteTable<NomenclatureEntry> TABLE = new SqliteTable<>(
            """
            CREATE TABLE IF NOT EXISTS nomenclature (
                nomenclature TEXT NOT NULL,
                code TEXT NOT NULL,
                name TEXT NOT NULL,
                synonyms TEXT,
                embedding BLOB,
                synonym_embeddings BLOB,
                PRIMARY KEY (nomenclature, code)
            )""",
            "SELECT nomenclature, code, name, synonyms, embedding FROM nomenclature",
            "INSERT OR REPLACE INTO nomenclature (nomenclature, code, name, synonyms) VALUES (?, ?, ?, ?)",
            rs -> new NomenclatureEntry(
                    Nomenclature.valueOf(rs.getString("nomenclature")),
                    rs.getString("code"),
                    rs.getString("name"),
                    splitSynonyms(rs.getString("synonyms")),
                    Vectors.fromBytes(rs.getBytes("embedding"))),
            (entry, stmt) -> {
                stmt.setString(1, entry.nomenclature().name());
                stmt.setString(2, entry.code());
                stmt.setString(3, entry.name());
                stmt.setString(4, joinSynonyms(entry.synonyms()));
            });

    // синонимы в одной колонке, по строке на синоним; в самих терминах переводов строк нет
    static String joinSynonyms(List<String> synonyms) {
        return synonyms.isEmpty() ? null : String.join("\n", synonyms);
    }

    static List<String> splitSynonyms(String column) {
        return column == null || column.isEmpty() ? List.of() : List.of(column.split("\n"));
    }

    private NomenclatureTable() {}
}
