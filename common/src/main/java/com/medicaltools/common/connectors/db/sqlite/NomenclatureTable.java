package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.vector.Vectors;

// схема и мапперы таблицы nomenclature
final class NomenclatureTable {

    // INSERT OR REPLACE затирает уже посчитанный эмбеддинг — после импорта нужно перезапустить EmbedMain
    static final SqliteTable<NomenclatureEntry> TABLE = new SqliteTable<>(
            """
            CREATE TABLE IF NOT EXISTS nomenclature (
                code TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                embedding BLOB
            )""",
            "SELECT code, name, embedding FROM nomenclature",
            "INSERT OR REPLACE INTO nomenclature (code, name) VALUES (?, ?)",
            rs -> new NomenclatureEntry(
                    rs.getString("code"),
                    rs.getString("name"),
                    Vectors.fromBytes(rs.getBytes("embedding"))),
            (entry, stmt) -> {
                stmt.setString(1, entry.code());
                stmt.setString(2, entry.name());
            });

    private NomenclatureTable() {}
}
