package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.db.DbConnector;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

// общий SQLite-коннектор: про конкретную сущность знает только переданная SqliteTable<T>
public class SqliteDbConnector<T> implements DbConnector<T> {

    protected final Connection connection;
    protected final SqliteTable<T> table;

    public SqliteDbConnector(String dbPath, SqliteTable<T> table) {
        this.table = table;
        try {
            this.connection = DriverManager.getConnection("jdbc:sqlite:" + dbPath);
        } catch (SQLException e) {
            throw new ConnectorException("Cannot open SQLite database " + dbPath + ": " + e.getMessage(), e);
        }
    }

    @Override
    public void initSchema() {
        try (Statement stmt = connection.createStatement()) {
            stmt.execute(table.createSql());
        } catch (SQLException e) {
            throw error("initSchema", e);
        }
    }

    @Override
    public void saveAll(List<T> entries) {
        try {
            connection.setAutoCommit(false);
            try (PreparedStatement stmt = connection.prepareStatement(table.insertSql())) {
                for (T entry : entries) {
                    table.unmapper().unmap(entry, stmt);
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
    public List<T> findAll() {
        return query(table.selectSql());
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw error("close", e);
        }
    }

    protected List<T> query(String sql) {
        List<T> entries = new ArrayList<>();
        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {
            while (rs.next()) {
                entries.add(table.mapper().map(rs));
            }
        } catch (SQLException e) {
            throw error(sql, e);
        }
        return entries;
    }

    protected static ConnectorException error(String operation, SQLException e) {
        return new ConnectorException("SQLite " + operation + " failed: " + e.getMessage(), e);
    }
}
