package com.medicaltools.common.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NomenclatureTest {

    @Test
    void ccamRecognizesFourLettersThreeDigits() {
        assertTrue(Nomenclature.CCAM.isCode("DDAF001"));
        assertTrue(Nomenclature.CCAM.isCode(" ddaf001 "));
        assertFalse(Nomenclature.CCAM.isCode("DDAF01"));
        assertFalse(Nomenclature.CCAM.isCode("DDAF0011"));
        assertFalse(Nomenclature.CCAM.isCode("I251"));
    }

    @Test
    void cim10RecognizesCodesWithAndWithoutDot() {
        assertTrue(Nomenclature.CIM10.isCode("I25"));
        assertTrue(Nomenclature.CIM10.isCode("I251"));
        assertTrue(Nomenclature.CIM10.isCode("I25.1"));
        assertTrue(Nomenclature.CIM10.isCode("E11.9"));
        assertFalse(Nomenclature.CIM10.isCode("I2"));
        assertFalse(Nomenclature.CIM10.isCode("125.1"));
        assertFalse(Nomenclature.CIM10.isCode("DDAF001"));
    }

    @Test
    void cim10RecognizesLongAndExtendedAtihCodes() {
        assertTrue(Nomenclature.CIM10.isCode("E1100"));
        assertTrue(Nomenclature.CIM10.isCode("W26952"));
        assertTrue(Nomenclature.CIM10.isCode("C169+0"));
        assertTrue(Nomenclature.CIM10.isCode("B24+0"));
        assertTrue(Nomenclature.CIM10.isCode("F03+12"));
        assertTrue(Nomenclature.CIM10.isCode("C16.9+0"));
        assertFalse(Nomenclature.CIM10.isCode("I2510000"));
        assertFalse(Nomenclature.CIM10.isCode("I25+"));
        assertFalse(Nomenclature.CIM10.isCode("I25A"));
    }

    @Test
    void cim10FindsExtendedCodesInText() {
        assertEquals(List.of("C169+0", "E1100"),
                Nomenclature.CIM10.findCodes("C16.9+0 puis E11.00").toList());
        // "+" без цифры после него — не часть кода
        assertEquals(List.of("I25", "E11"), Nomenclature.CIM10.findCodes("I25+ E11").toList());
    }

    @Test
    void normalizeUppercasesAndDropsDot() {
        assertEquals("I251", Nomenclature.normalize(" i25.1 "));
        assertEquals("I251", Nomenclature.normalize("I251"));
        assertEquals("DDAF001", Nomenclature.normalize("ddaf001"));
    }

    @Test
    void findCodesReturnsNormalizedCodesInOrder() {
        assertEquals(List.of("I251", "E119"),
                Nomenclature.CIM10.findCodes("I25.1\ne11.9").toList());
        assertEquals(List.of("DDAF001"),
                Nomenclature.CCAM.findCodes("Le code est DDAF001.").toList());
    }

    @Test
    void findCodesReturnsNothingForAucun() {
        assertEquals(List.of(), Nomenclature.CIM10.findCodes("AUCUN").toList());
        assertEquals(List.of(), Nomenclature.CCAM.findCodes("AUCUN").toList());
    }

    @Test
    void displayAddsDotToCim10Only() {
        assertEquals("I25.1", Nomenclature.CIM10.display("I251"));
        assertEquals("E11.00", Nomenclature.CIM10.display("E1100"));
        assertEquals("C16.9+0", Nomenclature.CIM10.display("C169+0"));
        assertEquals("B24+0", Nomenclature.CIM10.display("B24+0"));
        assertEquals("I10", Nomenclature.CIM10.display("I10"));
        assertEquals("DDPF002", Nomenclature.CCAM.display("DDPF002"));
    }

    @Test
    void displayedCim10CodeNormalizesBack() {
        for (String code : List.of("I251", "E1100", "C169+0", "B24+0", "I10", "F03+12")) {
            assertEquals(code, Nomenclature.normalize(Nomenclature.CIM10.display(code)));
        }
    }
}
