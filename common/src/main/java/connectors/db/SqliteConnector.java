package connectors.db;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import models.NomenclatureEntry;

public class SqliteConnector implements ConnectorDB<NomenclatureEntry> {

    @Override
    public Connection connect(String dbPath) throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:" + dbPath);
    }

    @Override
    public void initSchema(Connection conn) throws SQLException {
        try (Statement stmt = conn.createStatement()) {
            stmt.execute(
                "CREATE TABLE IF NOT EXISTS nomenclature (code TEXT PRIMARY KEY, name TEXT NOT NULL)"
            );
        }
    }

    @Override
    public void saveAll(Connection conn, List<NomenclatureEntry> entries)
        throws SQLException {
        conn.setAutoCommit(false);
        try (
            PreparedStatement stmt = conn.prepareStatement(
                "INSERT OR REPLACE INTO nomenclature (code, name) VALUES (?, ?)"
            )
        ) {
            for (NomenclatureEntry entry : entries) {
                stmt.setString(1, entry.code());
                stmt.setString(2, entry.name());
                stmt.addBatch();
            }
            stmt.executeBatch();
            conn.commit();
        } finally {
            conn.setAutoCommit(true); // вернуть соединение в исходное состояние для дальнейшего использования
        }

        //         IntStream.range(0, items.size())   // 1) индексы: 0, 1, 2, ..., items.size()-1
        //             .boxed()                       // 2) int -> Integer, т.к. Collectors работают с объектами, не с примитивами
        //             .collect(Collectors.groupingBy(
        //                 i -> i / chunkSize,        // 3) ключ группировки
        //                 TreeMap::new,
        //                 Collectors.mapping(items::get, Collectors.toList())
        //             ));
    }

    @Override
    public List<NomenclatureEntry> loadAll(Connection conn)
        throws SQLException {
        List<NomenclatureEntry> entries = new ArrayList<>();
        try (
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(
                "SELECT code, name FROM nomenclature"
            )
        ) {
            while (rs.next()) {
                entries.add(
                    new NomenclatureEntry(
                        rs.getString("code"),
                        rs.getString("name")
                    )
                );
            }
        }
        return entries;
    }
}