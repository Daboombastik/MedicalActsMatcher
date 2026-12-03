package com.medicaltools.matcher;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TokenOverlapTest {

    private static final String TEXT = "Angioplastie de la coronaire droite avec pose d'un stent actif";

    private static final List<NomenclatureEntry> NOMENCLATURE = List.of(
            new NomenclatureEntry(Nomenclature.CCAM, "A000001", "Angioplastie coronaire avec stent", null),      // 3/3
            new NomenclatureEntry(Nomenclature.CCAM, "B000002", "Angioplastie artère rénale", null),             // 1/3
            new NomenclatureEntry(Nomenclature.CCAM, "C000003", "Radiographie du thorax", null),                 // 0/2
            new NomenclatureEntry(Nomenclature.CCAM, "D000004", "Angioplastie", null));                          // < 2 токенов

    @Test
    void retrieverSortsByOverlapAndAppliesThresholds() {
        List<String> codes = new TokenOverlapRetriever(NOMENCLATURE).retrieve(TEXT, 10).stream()
                .map(NomenclatureEntry::code).toList();
        assertEquals(List.of("A000001", "B000002"), codes);
    }

    @Test
    void retrieverRespectsTopK() {
        assertEquals(1, new TokenOverlapRetriever(NOMENCLATURE).retrieve(TEXT, 1).size());
    }

    @Test
    void matcherPicksBestOverlap() {
        // B000002 тоже проходит порог (1/3), но matcher отдаёт только лучшее
        assertEquals(List.of("A000001"),
                new TokenOverlapMatcher().match(TEXT, NOMENCLATURE).stream().map(NomenclatureEntry::code).toList());
        assertEquals(List.of(),
                new TokenOverlapMatcher().match("texte sans rapport", NOMENCLATURE));
    }
}
