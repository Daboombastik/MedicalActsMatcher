package com.medicaltools.matcher;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HybridRetrieverTest {

    private static NomenclatureEntry e(String code, String name, String... synonyms) {
        return new NomenclatureEntry(Nomenclature.CIM10, code, name, List.of(synonyms), new float[]{1});
    }

    private static List<String> codes(List<NomenclatureEntry> entries) {
        return entries.stream().map(NomenclatureEntry::code).toList();
    }

    private static final List<NomenclatureEntry> ENTRIES = List.of(
            e("R529", "Douleur, sans précision", "Douleur généralisée SAI"),
            e("R104", "Douleurs abdominales, autres et non précisées"),
            e("I489", "Fibrillation et flutter auriculaires, sans précision"),
            e("H652", "Otite moyenne séreuse chronique"),
            e("I251", "Cardiopathie artérioscléreuse", "Maladie des artères coronaires"));

    @Test
    void tokensIgnoreCaseAccentsStopWordsAndSuffixes() {
        assertEquals(List.of("hemato", "orbito", "tempor"), LexicalIndex.tokens("Hématome orbito-temporal, de la droite"),
                "side words are noise: CIM-10 rarely codes laterality");
        assertEquals(LexicalIndex.tokens("généralisée"), LexicalIndex.tokens("GENERALISE"));
        assertEquals(List.of(), LexicalIndex.tokens("de la, sans précision"));
    }

    @Test
    void lexicalSearchFindsExactWordsAndPrefersShortLabels() {
        var index = new LexicalIndex(ENTRIES);
        assertEquals(List.of("R529", "R104"), codes(index.search("Douleur généralisée", 10)),
                "synonym word généralisée and the shorter label win");
        assertEquals(List.of("I489"), codes(index.search("Fibrillation atriale", 10)));
        assertEquals(List.of(), codes(index.search("xyz", 10)));
    }

    @Test
    void fusesBothRankingsByReciprocalRank() {
        // по смыслу: H652 первым (ложное сходство), I251 вторым; по словам — только I251: в сумме I251 первый
        CandidateRetriever semantic = new ScriptedRetriever(Map.of("Occlusion coronaire droite",
                List.of(ENTRIES.get(3), ENTRIES.get(4))));
        var hybrid = new HybridRetriever(semantic, new LexicalIndex(ENTRIES));

        var result = hybrid.retrieve("Occlusion coronaire droite", 2);
        assertEquals("I251", result.getFirst().code(), "found by both lists");
        assertTrue(result.stream().allMatch(x -> x.embedding() == null));
    }
}
