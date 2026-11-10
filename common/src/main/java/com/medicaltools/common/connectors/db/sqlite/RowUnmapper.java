package com.medicaltools.common.connectors.db.sqlite;

import java.sql.PreparedStatement;
import java.sql.SQLException;

// T → параметры PreparedStatement (в порядке ? из SqliteTable.insertSql)
@FunctionalInterface
public interface RowUnmapper<T> {
    void unmap(T entity, PreparedStatement stmt) throws SQLException;
}
