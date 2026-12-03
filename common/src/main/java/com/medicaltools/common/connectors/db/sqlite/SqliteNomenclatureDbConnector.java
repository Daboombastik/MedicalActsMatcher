package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.vector.Vectors;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

public final class SqliteNomenclatureDbConnector
        extends SqliteDbConnector<NomenclatureEntry>
        implements NomenclatureDbConnector {

    public SqliteNomenclatureDbConnector(String dbPath) {
        super(dbPath, NomenclatureTable.TABLE);
    }

    @Override
    public List<NomenclatureEntry> findWithoutEmbedding() {
        return query(table.selectSql() + " WHERE embedding IS NULL");
    }

    @Override
    public List<NomenclatureEntry> findWithEmbedding(Nomenclature nomenclature) {
        try {
            return findBy("WHERE nomenclature = ? AND embedding IS NOT NULL", nomenclature.name());
        } catch (SQLException e) {
            throw error("findWithEmbedding(" + nomenclature + ")", e);
        }
    }

    @Override
    public void saveEmbedding(NomenclatureEntry entry, float[] embedding) {
        try (PreparedStatement stmt = connection.prepareStatement(
                "UPDATE nomenclature SET embedding = ? WHERE nomenclature = ? AND code = ?")) {
            stmt.setBytes(1, Vectors.toBytes(embedding));
            stmt.setString(2, entry.nomenclature().name());
            stmt.setString(3, entry.code());
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw error("saveEmbedding(" + entry.nomenclature() + " " + entry.code() + ")", e);
        }
    }
}
