package connectors.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import connectors.Connector;

public interface ConnectorDB<T> extends Connector {
    Connection connect(String dbPath) throws SQLException;

    void initSchema(Connection conn) throws SQLException;

    void saveAll(Connection conn, List<T> entries) throws SQLException;

    List<T> loadAll(Connection conn) throws SQLException;
}