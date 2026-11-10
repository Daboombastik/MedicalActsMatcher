package com.medicaltools.common.connectors.db.sqlite;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// SqliteDbConnector<T> работает с любой сущностью — достаточно описать её таблицу
class SqliteDbConnectorTest {

    record PatientRecord(String id, String name) {}

    static final SqliteTable<PatientRecord> PATIENTS = new SqliteTable<>(
            "CREATE TABLE IF NOT EXISTS patient (id TEXT PRIMARY KEY, name TEXT NOT NULL)",
            "SELECT id, name FROM patient",
            "INSERT OR REPLACE INTO patient (id, name) VALUES (?, ?)",
            rs -> new PatientRecord(rs.getString("id"), rs.getString("name")),
            (p, stmt) -> {
                stmt.setString(1, p.id());
                stmt.setString(2, p.name());
            });

    @TempDir
    Path dir;

    @Test
    void storesAnyEntityDescribedBySqliteTable() {
        String dbPath = dir.resolve("test.db").toString();
        List<PatientRecord> patients = List.of(new PatientRecord("p1", "Dupont"), new PatientRecord("p2", "Martin"));

        try (SqliteDbConnector<PatientRecord> db = new SqliteDbConnector<>(dbPath, PATIENTS)) {
            db.initSchema();
            db.saveAll(patients);
        }
        try (SqliteDbConnector<PatientRecord> db = new SqliteDbConnector<>(dbPath, PATIENTS)) {
            assertEquals(patients, db.findAll());
        }
    }

    @Test
    void failedBatchIsRolledBack() {
        String dbPath = dir.resolve("test.db").toString();
        try (SqliteDbConnector<PatientRecord> db = new SqliteDbConnector<>(dbPath, PATIENTS)) {
            db.initSchema();
            // name NOT NULL — вторая запись ломает весь батч
            assertThrows(RuntimeException.class,
                    () -> db.saveAll(List.of(new PatientRecord("p1", "Dupont"), new PatientRecord("p2", null))));
            assertTrue(db.findAll().isEmpty());
        }
    }
}
