package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SqliteNomenclatureDbConnectorTest {

    @TempDir
    Path dir;

    @Test
    void savesAndLoadsEntriesAndEmbeddings() {
        String dbPath = dir.resolve("test.db").toString();
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dbPath)) {
            db.initSchema();
            db.saveAll(List.of(
                    new NomenclatureEntry("AAAA001", "Acte un", null),
                    new NomenclatureEntry("BBBB002", "Acte deux", null)));

            assertEquals(2, db.findAll().size());
            assertEquals(2, db.findWithoutEmbedding().size());
            assertTrue(db.findWithEmbedding().isEmpty());

            db.saveEmbedding("BBBB002", new float[]{1f, 2f});
        }

        // переоткрываем — данные действительно на диске
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dbPath)) {
            List<NomenclatureEntry> withEmbedding = db.findWithEmbedding();
            assertEquals(1, withEmbedding.size());
            assertEquals("BBBB002", withEmbedding.get(0).code());
            assertArrayEquals(new float[]{1f, 2f}, withEmbedding.get(0).embedding());
            assertEquals(List.of("AAAA001"),
                    db.findWithoutEmbedding().stream().map(NomenclatureEntry::code).toList());
            assertNull(db.findAll().stream().filter(e -> e.code().equals("AAAA001")).findFirst()
                    .orElseThrow().embedding());
        }
    }
}
