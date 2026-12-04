package com.medicaltools.matcher.eval;

import com.medicaltools.common.model.Nomenclature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EvalCaseTest {

    private static final String EXPECTED = """
            # traumatisme
            S00.1                  # DP
            e11.20 | E11.70
            I48.9
            !S06                   # pas d'atteinte intracrânienne dans le texte
            """;

    private static EvalCase sample() {
        return EvalCase.parse("trauma", Nomenclature.CIM10, "texte", EXPECTED);
    }

    @Test
    void parsesGroupsForbiddenAndComments() {
        var c = sample();
        assertEquals(List.of(Set.of("S001"), Set.of("E1120", "E1170"), Set.of("I489")), c.expected());
        assertEquals(List.of("S06"), c.forbidden());
    }

    @Test
    void rejectsWrongCodesAndEmptyFile() {
        assertThrows(IllegalArgumentException.class,
                () -> EvalCase.parse("x", Nomenclature.CIM10, "t", "DDPF002"), "CCAM code in a CIM-10 case");
        assertThrows(IllegalArgumentException.class,
                () -> EvalCase.parse("x", Nomenclature.CIM10, "t", "# rien\n!S06"));
    }

    @Test
    void separatesLostByRetrievalFromLostByChoice() {
        // E11.70 найден (вариант группы); I48.9 был в кандидатах, но не выбран; S00.1 до LLM не дошёл
        var r = sample().score(List.of("S06.5", "E1170", "R529"), Set.of("S065", "E1170", "R529", "I489"), 1500);

        assertEquals(List.of(Set.of("E1120", "E1170")), r.found());
        assertEquals(List.of(Set.of("I489")), r.notChosen());
        assertEquals(List.of(Set.of("S001")), r.notRetrieved());
        assertEquals(List.of("S065", "R529"), r.extra());
        assertEquals(List.of("S065"), r.forbiddenHits());
        assertFalse(r.mainOk());
        assertEquals(3, r.expectedCount());
    }

    @Test
    void mainCodeIsFirstReturnedInFirstGroup() {
        assertTrue(sample().score(List.of("S00.1", "I489"), Set.of(), 0).mainOk());
        assertFalse(sample().score(List.of("I489", "S001"), Set.of(), 0).mainOk());
        assertFalse(sample().score(List.of(), Set.of(), 0).mainOk());
    }

    @Test
    void summaryAddsUpCases() {
        var a = sample().score(List.of("S001", "R529"), Set.of("S001", "R529", "I489"), 2000);
        var b = sample().score(List.of("S065"), Set.of("S065"), 4000);
        String s = EvalMain.summary(List.of(a, b));
        assertTrue(s.contains("найдено:            1/6 (17%)"), s);
        assertTrue(s.contains("не дошло до LLM:  4"), s);
        assertTrue(s.contains("потеряно выбором: 1"), s);
        assertTrue(s.contains("1/3 кодов верные (33%), лишних 2"), s);
        assertTrue(s.contains("запрещённых кодов:  1"), s);
        assertTrue(s.contains("главный код верный: 1/2"), s);
        assertTrue(s.contains("6 с всего, 3 с на документ"), s);
    }

    @Test
    void loadsCasesFromDirectory(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("b.txt"), "texte b");
        Files.writeString(dir.resolve("b.expected"), "I10");
        Files.writeString(dir.resolve("a.txt"), "texte a");
        Files.writeString(dir.resolve("a.expected"), "I25.1");
        Files.writeString(dir.resolve("notes.md"), "ignored");

        var cases = EvalMain.loadCases(dir, Nomenclature.CIM10);
        assertEquals(List.of("a", "b"), cases.stream().map(EvalCase::name).toList());
        assertEquals("texte a", cases.getFirst().text());
    }
}
