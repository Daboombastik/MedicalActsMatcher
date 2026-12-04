package com.medicaltools.common.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NomenclatureEntryTest {

    @Test
    void nullSynonymsBecomeEmptyList() {
        assertEquals(List.of(), new NomenclatureEntry(Nomenclature.CIM10, "K769", "x", null, null).synonyms());
        assertEquals(List.of(), new NomenclatureEntry(Nomenclature.CIM10, "K769", "x", null).synonyms());
    }

    @Test
    void synonymsAreCopied() {
        var source = new ArrayList<>(List.of("a"));
        var entry = new NomenclatureEntry(Nomenclature.CIM10, "I10", "x", source, null);
        source.add("b");
        assertEquals(List.of("a"), entry.synonyms());
    }
}
