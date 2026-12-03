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
}
