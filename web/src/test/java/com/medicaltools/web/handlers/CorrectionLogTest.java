package com.medicaltools.web.handlers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CorrectionLogTest {

    private static List<String> pairs(List<String> proposed, List<String> problems) {
        return CorrectionLog.corrections(proposed, problems).stream().map(p -> p[0] + " -> " + p[1]).toList();
    }

    @Test
    void pairsRemovedWithAddedLinesInOrder() {
        assertEquals(List.of("Hématome orbitaire -> Contusion péri-oculaire"),
                pairs(List.of("Chute", "Hématome orbitaire"), List.of(" Chute ", "Contusion péri-oculaire")));
        assertEquals(List.of("Douleur -> Fibrillation auriculaire", " -> Anticoagulants"),
                pairs(List.of("Chute", "Douleur"), List.of("Chute", "", "Fibrillation auriculaire", "Anticoagulants")),
                "extra added line has an empty 'proposed'");
        assertEquals(List.of("Douleur -> "), pairs(List.of("Chute", "Douleur"), List.of("Chute")), "deleted line");
        assertEquals(List.of(), pairs(List.of("Chute"), List.of("Chute")), "nothing changed");
    }

    @Test
    void appendsTabSeparatedLinesAndSkipsUnchanged(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("corrections.tsv");
        var log = new CorrectionLog(file);
        log.record(List.of("Chute"), List.of("Chute"));
        assertFalse(Files.exists(file), "no correction, no file");

        log.record(List.of("Hématome\torbitaire"), List.of("Contusion"));
        log.record(List.of("A"), List.of("B"));
        List<String> lines = Files.readAllLines(file);
        assertEquals(2, lines.size());
        assertTrue(lines.get(0).endsWith("\tHématome orbitaire\tContusion"), lines.get(0));
        assertTrue(lines.get(1).endsWith("\tA\tB"), lines.get(1));
    }
}
