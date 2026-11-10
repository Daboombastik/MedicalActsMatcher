package com.medicaltools.common.connectors.db.sqlite;

// всё, что SqliteDbConnector<T> должен знать о таблице для сущности T
public record SqliteTable<T>(
        String createSql,
        String selectSql,   // без WHERE — под-классы дописывают условия сами
        String insertSql,
        RowMapper<T> mapper,
        RowUnmapper<T> unmapper) {}
