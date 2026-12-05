package com.medicaltools.matcher;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class TermDictionaryTest {

    private static final TermDictionary DICT = TermDictionary.parse(List.of(
            "# commentaire",
            "[texte]",
            "FA\tfibrillation auriculaire",
            "Eliquis\tEliquis (anticoagulant)",
            "",
            "[problèmes]",
            "hématome orbito-temporal\tcontusion de la paupière et de la région péri-oculaire",
            "insuffisance rénale chronique\tmaladie rénale chronique",
            "insuffisance rénale chronique terminale\tmaladie rénale chronique stade 5",
            "fibrillation\tNE PAS APPLIQUER À UN REMPLACEMENT"));

    @Test
    void abbreviationIsCaseSensitiveWholeWord() {
        assertEquals("patient sous Eliquis (anticoagulant) pour une fibrillation auriculaire, FAux",
                DICT.applyToText("patient sous eliquis pour une FA, FAux"));
        assertEquals("fa", DICT.applyToText("fa"), "lower-case is not the abbreviation");
    }

    @Test
    void problemTermIgnoresCaseAccentsDashAndPlural() {
        assertEquals("Contusion de la paupière et de la région péri-oculaire droit",
                DICT.applyToProblem("Hematome orbito temporal droit"));
        assertEquals("Contusion de la paupière et de la région péri-oculaire",
                DICT.applyToProblem("hématomes orbito-temporales"), "feminine and plural");
    }

    @Test
    void longestTermWinsAndReplacementIsNotReplacedAgain() {
        assertEquals("Maladie rénale chronique stade 5", DICT.applyToProblem("Insuffisance rénale chronique terminale"));
        assertEquals("Maladie rénale chronique stade 4", DICT.applyToProblem("insuffisance rénale chronique stade 4"));
        assertEquals("fibrillation auriculaire", DICT.applyToText("FA"), "[texte] rules only");
    }

    @Test
    void badLineIsReportedWithNumber() {
        var e = assertThrows(IllegalArgumentException.class,
                () -> TermDictionary.parse(List.of("[texte]", "FA fibrillation")));
        assertTrue(e.getMessage().contains("line 2"), e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> TermDictionary.parse(List.of("FA\tx")),
                "rule outside a section");
    }

    @Test
    void builtInDictionaryLoads() {
        var dict = TermDictionary.load(Optional.empty());
        assertTrue(dict.size() > 100, "size " + dict.size());
        assertEquals("patient sous Eliquis (anticoagulant) pour une fibrillation auriculaire, hypertension artérielle",
                dict.applyToText("patient sous Eliquis pour une FA, HTA"));
        assertEquals("Contusion de la paupière et de la région péri-oculaire droit",
                dict.applyToProblem("hématome orbito-temporal droit"));
        assertEquals("Fibrillation auriculaire", dict.applyToProblem("fibrillation atriale"));
    }
}
