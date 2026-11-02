package com.medicaltools.common.connectors.db.sqlite;

import java.sql.ResultSet;
import java.sql.SQLException;

// текущая строка ResultSet → T
@FunctionalInterface
public interface RowMapper<T> {
    T map(ResultSet rs) throws SQLException;
}
