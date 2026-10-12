package connectors.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import models.NomenclatureEntry;

public interface Connector {
    Connection connect(String dbPath) throws SQLException;

    void initSchema(Connection conn) throws SQLException;

    void saveAll(Connection conn, List<NomenclatureEntry> entries) throws SQLException;

    List<NomenclatureEntry> loadAll(Connection conn) throws SQLException;
}
