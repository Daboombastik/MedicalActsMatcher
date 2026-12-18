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
        inTransaction("saveAll", () -> insertAll(entries));
    }

    protected void insertAll(List<T> entries) throws SQLException {
        try (PreparedStatement stmt = connection.prepareStatement(table.insertSql())) {
            for (T entry : entries) {
                table.unmapper().unmap(entry, stmt);
                stmt.addBatch();
            }
            stmt.executeBatch();
        }
    }

    @FunctionalInterface
    protected interface SqlAction {
        void run() throws SQLException;
    }

    // всё или ничего: при ошибке откат, база остаётся прежней
    protected void inTransaction(String operation, SqlAction action) {
        try {
            connection.setAutoCommit(false);
            try {
                action.run();
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw error(operation, e);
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

    protected List<T> findBy(String where, Object... params) throws SQLException {
        String sql = where == null ? table.selectSql() : String.join(" ", table.selectSql(), where);
        List<T> entries = new ArrayList<>();
        try (PreparedStatement stmt = prepare(sql, params);
             ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                entries.add(table.mapper().map(rs));
            }
            return entries;
        }
    }

    private PreparedStatement prepare(String sql, Object... params) throws SQLException {
        PreparedStatement stmt = connection.prepareStatement(sql);
        try {
            for (int i = 0; i < params.length; i++) {
                stmt.setObject(i + 1, params[i]);
            }
            return stmt;
        } catch (SQLException e) {
            stmt.close();
            throw e;
        }
    }
}
