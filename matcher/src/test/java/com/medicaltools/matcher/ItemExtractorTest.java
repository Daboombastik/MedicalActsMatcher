package com.medicaltools.matcher;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ItemExtractorTest {

    @Test
    void parsesOneDiagnosisPerLineWithoutListMarkers() {
        assertEquals(List.of("Cardiopathie ischémique chronique", "Diabète sucré de type 2", "Hypertension"),
                ItemExtractor.parseItems(
                        "- Cardiopathie ischémique chronique\n\n2) Diabète sucré de type 2\n• Hypertension\n- Hypertension"));
        assertEquals(List.of("Maladie coronarienne ischémique", "Diabète"),
                ItemExtractor.parseItems("Maladie coronarienne ischémique (ICD-10: I25.10)\nDiabète (CIM-10 E11)"));
        assertEquals(List.of("Angioplastie coronaire avec stent"),
                ItemExtractor.parseItems("1. Angioplastie coronaire avec stent (CCAM DDAF006)"));
        assertEquals(List.of("Occlusion coronaire", "Hépatite (chronique)"),
                ItemExtractor.parseItems("Occlusion coronaire (I25.510)\nHépatite (chronique)"));
        assertEquals(List.of(), ItemExtractor.parseItems("AUCUN"));
        assertEquals(List.of(), ItemExtractor.parseItems("aucun diagnostic.\n"));
        assertEquals(List.of("Maladie coronarienne"), ItemExtractor.parseItems("Maladie coronarienne\n</texte>"),
                "echoed prompt tags are dropped");
    }

    @Test
    void capsNumberOfDiagnoses() {
        String many = String.join("\n", java.util.stream.IntStream.rangeClosed(0, ItemExtractor.MAX_ITEMS)
                .mapToObj(i -> "diag " + i).toList());
        var result = new ItemExtractor(new FakeLlmConnector(many), "%s").extractItems("texte");
        assertEquals(ItemExtractor.MAX_ITEMS, result.items().size());
        assertTrue(result.truncated(), "dropped lines are reported");
        assertFalse(new ItemExtractor(new FakeLlmConnector("Diabète"), "%s").extractItems("texte").truncated());
    }

    @Test
    void sendsDocumentInGivenPrompt() {
        var llm = new FakeLlmConnector("Diabète");
        assertEquals(List.of("Diabète"), new ItemExtractor(llm, "Cherche dans <%s>").extract("texte"));
        assertEquals("Cherche dans <texte>", llm.lastPrompt);
    }
}
