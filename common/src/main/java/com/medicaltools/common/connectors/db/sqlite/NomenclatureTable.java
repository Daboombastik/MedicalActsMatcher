package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.vector.Vectors;

// схема и мапперы таблицы nomenclature; в одной таблице живут все номенклатуры (CCAM, CIM-10)
final class NomenclatureTable {

    // INSERT OR REPLACE затирает уже посчитанный эмбеддинг — после импорта нужно перезапустить EmbedMain
    static final SqliteTable<NomenclatureEntry> TABLE = new SqliteTable<>(
            """
            CREATE TABLE IF NOT EXISTS nomenclature (
                nomenclature TEXT NOT NULL,
                code TEXT NOT NULL,
                name TEXT NOT NULL,
                embedding BLOB,
                PRIMARY KEY (nomenclature, code)
            )""",
            "SELECT nomenclature, code, name, embedding FROM nomenclature",
            "INSERT OR REPLACE INTO nomenclature (nomenclature, code, name) VALUES (?, ?, ?)",
            rs -> new NomenclatureEntry(
                    Nomenclature.valueOf(rs.getString("nomenclature")),
                    rs.getString("code"),
                    rs.getString("name"),
                    Vectors.fromBytes(rs.getBytes("embedding"))),
            (entry, stmt) -> {
                stmt.setString(1, entry.nomenclature().name());
                stmt.setString(2, entry.code());
                stmt.setString(3, entry.name());
            });

    private NomenclatureTable() {}
}
