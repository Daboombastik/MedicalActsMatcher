package connectors.db;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

import models.NomenclatureEntry;
import utils.Utils;

public class SqliteConnector implements ConnectorDB<Connection, NomenclatureEntry> {

    private Connection connection;
    private final String dbPath;

    public SqliteConnector(String dbPath) {
        this.dbPath = dbPath;
    }

    @Override
    public Connection connect() throws Exception {
        return this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
    }

    @Override
    public void close() throws Exception {
        this.connection.close();
    }

    public void initSchema() throws Exception {
        try (Statement stmt = this.connection.createStatement()) {
            stmt.execute(
                    """
                            CREATE TABLE IF NOT EXISTS nomenclature (
                                code TEXT PRIMARY KEY,
                                name TEXT NOT NULL,
                                embedding BLOB
                            )"""
            );
        }
    }

    public void saveAll(List<NomenclatureEntry> entries)
            throws Exception {
        this.connection.setAutoCommit(false);
        try (
                PreparedStatement stmt = this.connection.prepareStatement(
                        "INSERT OR REPLACE INTO nomenclature (code, name) VALUES (?, ?)"
                )
        ) {
            for (NomenclatureEntry entry : entries) {
                stmt.setString(1, entry.code());
                stmt.setString(2, entry.name());
                stmt.addBatch();
            }
            stmt.executeBatch();
            this.connection.commit();
        } finally {
            this.connection.setAutoCommit(true); // вернуть соединение в исходное состояние для дальнейшего использования
        }

        //         IntStream.range(0, items.size())   // 1) индексы: 0, 1, 2, ..., items.size()-1
        //             .boxed()                       // 2) int -> Integer, т.к. Collectors работают с объектами, не с примитивами
        //             .collect(Collectors.groupingBy(
        //                 i -> i / chunkSize,        // 3) ключ группировки
        //                 TreeMap::new,
        //                 Collectors.mapping(items::get, Collectors.toList())
        //             ));
    }

    public List<NomenclatureEntry> loadAll()
            throws SQLException {
        List<NomenclatureEntry> entries = new ArrayList<>();
        try (
                Statement stmt = this.connection.createStatement();
                ResultSet rs = stmt.executeQuery(
                        "SELECT code, name FROM nomenclature"
                )
        ) {
            while (rs.next()) {
                entries.add(
                        new NomenclatureEntry(
                                rs.getString("code"),
                                rs.getString("name"),
                                Utils.fromBytes(rs.getBytes("embedding"))
                        )
                );
            }
        }
        return entries;
    }

    // сохранить эмбеддинг для конкретного кода
    public void saveEmbedding(String code, float[] vector) throws SQLException {
        try (PreparedStatement stmt = this.connection.prepareStatement(
                "UPDATE nomenclature SET embedding = ? WHERE code = ?")) {
            stmt.setBytes(1, Utils.toBytes(vector));
            stmt.setString(2, code);
            stmt.executeUpdate();
        }
    }

    // загрузить все записи у которых эмбеддинг ещё не посчитан
    public List<NomenclatureEntry> loadWithoutEmbedding() throws SQLException {
        List<NomenclatureEntry> entries = new ArrayList<>();
        try (Statement stmt = this.connection.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT code, name FROM nomenclature WHERE embedding IS NULL")) {
            while (rs.next()) {
                entries.add(
                        new NomenclatureEntry(
                                rs.getString("code"),
                                rs.getString("name"),
                                null)
                );
            }
        }
        return entries;
    }

    // загрузить всё с эмбеддингами для поиска
    public List<NomenclatureEntry> loadAllWithEmbedding() throws SQLException {
        List<NomenclatureEntry> entries = new ArrayList<>();
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT code, name, embedding FROM nomenclature WHERE embedding IS NOT NULL")) {
            while (rs.next()) {
                entries.add(new NomenclatureEntry(
                        rs.getString("code"),
                        rs.getString("name"),
                        Utils.fromBytes(rs.getBytes("embedding"))
                ));
            }
        }
        return entries;
    }
}
