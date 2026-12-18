package com.medicaltools.common.connectors.db.sqlite;

import com.medicaltools.common.connectors.ConnectorException;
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
    void replaceAllDropsObsoleteCodesOfThatNomenclatureOnly() {
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dir.resolve("replace.db").toString())) {
            db.initSchema();
            db.saveAll(List.of(
                    new NomenclatureEntry(CCAM, "AAAA001", "Acte supprimé", null),
                    new NomenclatureEntry(CIM10, "I10", "Hypertension", null)));

            db.replaceAll(CCAM, List.of(new NomenclatureEntry(CCAM, "BBBB002", "Acte deux", null)));
            assertEquals(List.of("BBBB002", "I10"),
                    db.findAll().stream().map(NomenclatureEntry::code).sorted().toList());

            assertThrows(IllegalArgumentException.class, () -> db.replaceAll(CCAM, List.of()));
            // name null нарушает NOT NULL: удаление откатывается вместе с вставкой
            assertThrows(RuntimeException.class,
                    () -> db.replaceAll(CCAM, List.of(new NomenclatureEntry(CCAM, "CCCC003", null, null))));
            assertEquals(2, db.findAll().size(), "failed import keeps the old entries");
        }
    }

    @Test
    void missingTableIsReportedAsConnectorError() {
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dir.resolve("empty.db").toString())) {
            assertThrows(ConnectorException.class, () -> db.findWithEmbedding(CCAM));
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

    @Test
    void storesSynonymEmbeddingsAndResetsThemOnReimport() {
        String dbPath = dir.resolve("test.db").toString();
        var i10 = new NomenclatureEntry(CIM10, "I10", "Hypertension essentielle",
                List.of("Hypertension (artérielle)", "Tension artérielle élevée"), null);
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dbPath)) {
            db.initSchema();
            db.saveAll(List.of(i10, new NomenclatureEntry(CIM10, "K769", "Maladie du foie", null),
                    new NomenclatureEntry(CCAM, "AAAA001", "Acte", List.of("autre nom"), null)));

            assertEquals(List.of("AAAA001", "I10"), db.findWithoutSynonymEmbeddings().stream()
                    .map(NomenclatureEntry::code).sorted().toList(), "only entries with synonyms");
            assertThrows(IllegalArgumentException.class,
                    () -> db.saveSynonymEmbeddings(i10, List.of(new float[]{1f, 0f})), "one vector per synonym");

            db.saveSynonymEmbeddings(i10, List.of(new float[]{1f, 0f}, new float[]{0f, 1f}));
            var vectors = db.findSynonymEmbeddings(CIM10);
            assertEquals(java.util.Set.of("I10"), vectors.keySet());
            assertArrayEquals(new float[]{1f, 0f}, vectors.get("I10").get(0));
            assertArrayEquals(new float[]{0f, 1f}, vectors.get("I10").get(1));
            assertTrue(db.findSynonymEmbeddings(CCAM).isEmpty());

            db.saveAll(List.of(i10));
            assertTrue(db.findSynonymEmbeddings(CIM10).isEmpty(), "reimport drops stale synonym vectors");
        }
    }

    @Test
    void categoriesReplacedPerNomenclatureAndEmptyOnOldDatabase() {
        String dbPath = dir.resolve("categories.db").toString();
        try (SqliteNomenclatureDbConnector db = new SqliteNomenclatureDbConnector(dbPath)) {
            assertEquals(java.util.Map.of(), db.findCategories(CIM10), "database built before categories existed");
            db.saveCategories(CIM10, java.util.Map.of("S00", "Lésions superficielles de la tête", "I48", "Fibrillation"));
            db.saveCategories(CIM10, java.util.Map.of("I48", "Fibrillation et flutter auriculaires"));
            assertEquals(java.util.Map.of("I48", "Fibrillation et flutter auriculaires"), db.findCategories(CIM10),
                    "saving replaces the previous names");
            assertEquals(java.util.Map.of(), db.findCategories(CCAM));
        }
    }
}
