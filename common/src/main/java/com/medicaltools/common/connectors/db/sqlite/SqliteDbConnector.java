package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.db.DbConnector;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.vector.Vectors;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class SqliteDbConnector implements DbConnector {

    private final Connection connection;

    public SqliteDbConnector(String dbPath) {
        try {
            this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
        } catch (SQLException e) {
            throw new ConnectorException("Cannot open SQLite database " + dbPath + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void initSchema() {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute("""
                    CREATE TABLE IF NOT EXISTS nomenclature (
                        code TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        embedding BLOB
                    )""");
        } catch (SQLException e) {
            throw error("initSchema", e);
        }
    }

    // INSERT OR REPLACE затирает уже посчитанный эмбеддинг — после импорта нужно перезапустить EmbedMain
    @Override
    public void saveAll(List<NomenclatureEntry> entries) {
        try {
            connection.setAutoCommit(false);
            try (PreparedStatement stmt = connection.prepareStatement(
                    "INSERT OR REPLACE INTO nomenclature (code, name) VALUES (?, ?)")) {
                for (NomenclatureEntry entry : entries) {
                    stmt.setString(1, entry.code());
                    stmt.setString(2, entry.name());
                    stmt.addBatch();
                }
                stmt.executeBatch();
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw error("saveAll", e);
        }
    }

    @Override
    public List<NomenclatureEntry> findAll() {
        return query("SELECT code, name, embedding FROM nomenclature");
    }

    @Override
    public List<NomenclatureEntry> findWithoutEmbedding() {
        return query("SELECT code, name, embedding FROM nomenclature WHERE embedding IS NULL");
    }

    @Override
    public List<NomenclatureEntry> findWithEmbedding() {
        return query("SELECT code, name, embedding FROM nomenclature WHERE embedding IS NOT NULL");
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

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw error("close", e);
        }
    }

    private List<NomenclatureEntry> query(String sql) {
        List<NomenclatureEntry> entries = new ArrayList<>();
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                entries.add(new NomenclatureEntry(
                        rs.getString("code"),
                        rs.getString("name"),
                        Vectors.fromBytes(rs.getBytes("embedding"))));
            }
        } catch (SQLException e) {
            throw error(sql, e);
        }
        return entries;
    }

    private static ConnectorException error(String operation, SQLException e) {
        return new ConnectorException("SQLite " + operation + " failed: " + e.getMessage(), e);
    }
}
