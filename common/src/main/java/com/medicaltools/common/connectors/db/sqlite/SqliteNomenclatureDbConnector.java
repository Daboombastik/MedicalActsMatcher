package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.vector.Vectors;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SqliteNomenclatureDbConnector
        extends SqliteDbConnector<NomenclatureEntry>
        implements NomenclatureDbConnector {

    private static final String CREATE_CATEGORY = """
            CREATE TABLE IF NOT EXISTS category (
                nomenclature TEXT NOT NULL,
                code TEXT NOT NULL,
                name TEXT NOT NULL,
                PRIMARY KEY (nomenclature, code)
            )""";

    public SqliteNomenclatureDbConnector(String dbPath) {
        super(dbPath, NomenclatureTable.TABLE);
    }

    @Override
    public void initSchema() {
        super.initSchema();
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(CREATE_CATEGORY);
        } catch (SQLException e) {
            throw error("initSchema(category)", e);
        }
    }

    @Override
    public void saveCategories(Nomenclature nomenclature, Map<String, String> names) {
        inTransaction("saveCategories(" + nomenclature + ")", () -> {
            // таблица может быть не создана (база собрана раньше): до подготовки запросов, иначе "no such table"
            try (Statement create = connection.createStatement()) {
                create.execute(CREATE_CATEGORY);
            }
            try (PreparedStatement delete = connection.prepareStatement("DELETE FROM category WHERE nomenclature = ?");
                 PreparedStatement insert = connection.prepareStatement(
                         "INSERT INTO category (nomenclature, code, name) VALUES (?, ?, ?)")) {
                delete.setString(1, nomenclature.name());
                delete.executeUpdate();
                for (var e : names.entrySet()) {
                    insert.setString(1, nomenclature.name());
                    insert.setString(2, e.getKey());
                    insert.setString(3, e.getValue());
                    insert.addBatch();
                }
                insert.executeBatch();
            }
        });
    }

    @Override
    public void replaceAll(Nomenclature nomenclature, List<NomenclatureEntry> entries) {
        // пустой список — почти наверняка не тот файл: не стираем из-за него рабочую базу
        if (entries.isEmpty()) throw new IllegalArgumentException(nomenclature + ": no entries, nothing replaced");
        inTransaction("replaceAll(" + nomenclature + ")", () -> {
            try (PreparedStatement delete = connection.prepareStatement("DELETE FROM nomenclature WHERE nomenclature = ?")) {
                delete.setString(1, nomenclature.name());
                delete.executeUpdate();
            }
            insertAll(entries);
        });
    }

    @Override
    public Map<String, String> findCategories(Nomenclature nomenclature) {
        Map<String, String> names = new HashMap<>();
        try (PreparedStatement exists = connection.prepareStatement(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'category'");
             ResultSet table = exists.executeQuery()) {
            // база собрана до появления категорий — веб работает, просто без заголовков
            if (!table.next()) return names;
        } catch (SQLException e) {
            throw error("findCategories(" + nomenclature + ")", e);
        }
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT code, name FROM category WHERE nomenclature = ?")) {
            stmt.setString(1, nomenclature.name());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) names.put(rs.getString("code"), rs.getString("name"));
            }
        } catch (SQLException e) {
            throw error("findCategories(" + nomenclature + ")", e);
        }
        return names;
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

    @Override
    public List<NomenclatureEntry> findWithoutSynonymEmbeddings() {
        return query(table.selectSql() + " WHERE synonyms IS NOT NULL AND synonym_embeddings IS NULL");
    }

    @Override
    public void saveSynonymEmbeddings(NomenclatureEntry entry, List<float[]> embeddings) {
        if (embeddings.size() != entry.synonyms().size()) {
            throw new IllegalArgumentException(entry.code() + ": " + embeddings.size() + " vectors for "
                    + entry.synonyms().size() + " synonyms");
        }
        try (PreparedStatement stmt = connection.prepareStatement(
                "UPDATE nomenclature SET synonym_embeddings = ? WHERE nomenclature = ? AND code = ?")) {
            stmt.setBytes(1, Vectors.concatToBytes(embeddings));
            stmt.setString(2, entry.nomenclature().name());
            stmt.setString(3, entry.code());
            stmt.executeUpdate();
        } catch (SQLException e) {
            throw error("saveSynonymEmbeddings(" + entry.nomenclature() + " " + entry.code() + ")", e);
        }
    }

    @Override
    public Map<String, List<float[]>> findSynonymEmbeddings(Nomenclature nomenclature) {
        Map<String, List<float[]>> byCode = new HashMap<>();
        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT code, synonyms, synonym_embeddings FROM nomenclature"
                        + " WHERE nomenclature = ? AND synonym_embeddings IS NOT NULL")) {
            stmt.setString(1, nomenclature.name());
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    int count = NomenclatureTable.splitSynonyms(rs.getString("synonyms")).size();
                    byCode.put(rs.getString("code"), Vectors.splitFromBytes(rs.getBytes("synonym_embeddings"), count));
                }
            }
        } catch (SQLException e) {
            throw error("findSynonymEmbeddings(" + nomenclature + ")", e);
        }
        return byCode;
    }
}
