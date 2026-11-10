package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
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
    public List<NomenclatureEntry> findWithEmbedding() {
        return query(table.selectSql() + " WHERE embedding IS NOT NULL");
    }

    @Override
    public void saveEmbedding(String code, float[] embedding) {
        try (PreparedStatement stmt = connection.prepareStatement(
                "UPDATE nomenclature SET embedding = ? WHERE code = ?")) {
            stmt.setBytes(1, Vectors.toBytes(embedding));
            stmt.setString(2, code);
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw error("saveEmbedding(" + code + ")", e);
        }
    }
}
