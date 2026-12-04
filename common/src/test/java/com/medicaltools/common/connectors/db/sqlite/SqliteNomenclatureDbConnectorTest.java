package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static com.medicaltools.common.model.Nomenclature.CCAM;
import static com.medicaltools.common.model.Nomenclature.CIM10;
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
                    new NomenclatureEntry(CCAM, "AAAA001", "Acte un", null),
                    new NomenclatureEntry(CCAM, "BBBB002", "Acte deux", null)));

            assertEquals(2, db.findAll().size());
            assertEquals(2, db.findWithoutEmbedding().size());
            assertTrue(db.findWithEmbedding(CCAM).isEmpty());

            db.saveEmbedding(new NomenclatureEntry(CCAM, "BBBB002", "Acte deux", null), new float[]{1f, 2f});
        }

        // переоткрываем — данные действительно на диске
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dbPath)) {
            List<NomenclatureEntry> withEmbedding = db.findWithEmbedding(CCAM);
            assertEquals(1, withEmbedding.size());
            assertEquals(CCAM, withEmbedding.get(0).nomenclature());
            assertEquals("BBBB002", withEmbedding.get(0).code());
            assertArrayEquals(new float[]{1f, 2f}, withEmbedding.get(0).embedding());
            assertEquals(List.of("AAAA001"),
                    db.findWithoutEmbedding().stream().map(NomenclatureEntry::code).toList());
            assertNull(db.findAll().stream().filter(e -> e.code().equals("AAAA001")).findFirst()
                    .orElseThrow().embedding());
        }
    }

    @Test
    void keepsNomenclaturesApart() {
        String dbPath = dir.resolve("test.db").toString();
        // одинаковый code в разных номенклатурах — разные записи (PK = nomenclature + code)
        var ccam = new NomenclatureEntry(CCAM, "X001", "Acte", null);
        var cim10 = new NomenclatureEntry(CIM10, "X001", "Diagnostic", null);
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dbPath)) {
            db.initSchema();
            db.saveAll(List.of(ccam, cim10));
            assertEquals(2, db.findAll().size());

            db.saveEmbedding(cim10, new float[]{1f});

            assertTrue(db.findWithEmbedding(CCAM).isEmpty(), "embedding saved only for CIM10 entry");
            List<NomenclatureEntry> cim10WithEmbedding = db.findWithEmbedding(CIM10);
            assertEquals(1, cim10WithEmbedding.size());
            assertEquals("Diagnostic", cim10WithEmbedding.get(0).name());
            assertEquals(List.of(CCAM),
                    db.findWithoutEmbedding().stream().map(NomenclatureEntry::nomenclature).toList());
        }
    }

    @Test
    void storesSynonyms() {
        String dbPath = dir.resolve("test.db").toString();
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dbPath)) {
            db.initSchema();
            db.saveAll(List.of(
                    new NomenclatureEntry(CIM10, "I10", "Hypertension essentielle",
                            List.of("Hypertension (artérielle)", "Tension artérielle élevée"), null),
                    new NomenclatureEntry(CIM10, "K769", "Maladie du foie", null)));
        }
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dbPath)) {
            var byCode = db.findAll().stream()
                    .collect(java.util.stream.Collectors.toMap(NomenclatureEntry::code, e -> e));
            assertEquals(List.of("Hypertension (artérielle)", "Tension artérielle élevée"), byCode.get("I10").synonyms());
            assertEquals(List.of(), byCode.get("K769").synonyms());
        }
    }
}
