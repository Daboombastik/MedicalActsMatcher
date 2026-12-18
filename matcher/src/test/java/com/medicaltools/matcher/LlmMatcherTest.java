package com.medicaltools.matcher;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LlmMatcherTest {

    private static final List<NomenclatureEntry> CANDIDATES = List.of(
            new NomenclatureEntry(Nomenclature.CCAM, "DDAF006", "Dilatation intraluminale d'un vaisseau coronaire", null),
            new NomenclatureEntry(Nomenclature.CCAM, "DDPF002", "Désobstruction d'une occlusion coronaire", null));

    private static List<String> matchCode(String answer) {
        return new LlmMatcher(new FakeLlmConnector(answer), Nomenclature.CCAM)
                .match("texte", CANDIDATES)
                .stream()
                .map(NomenclatureEntry::code)
                .toList();
    }

    @Test
    void returnsCandidateNamedByModel() {
        assertEquals(List.of("DDPF002"), matchCode("DDPF002"));
        assertEquals(List.of("DDPF002"), matchCode("  Le code est : DDPF002.\n"));
    }

    @Test
    void acceptsLowercaseCode() {
        assertEquals(List.of("DDPF002"), matchCode("ddpf002"));
    }

    @Test
    void aucunMeansNoMatch() {
        assertEquals(List.of(), matchCode("AUCUN"));
    }

    @Test
    void ignoresCodesOutsideCandidates() {
        assertEquals(List.of(), matchCode("ZZZZ999"));
        assertEquals(List.of("DDAF006"), matchCode("ZZZZ999 ou DDAF006"));
        assertEquals(List.of(), matchCode("je ne sais pas"));
    }

    @Test
    void ccamKeepsOnlyFirstCode() {
        assertEquals(List.of("DDPF002"), matchCode("DDPF002 ou DDAF006"));
    }

    private static final List<NomenclatureEntry> CIM10_CANDIDATES = List.of(
            new NomenclatureEntry(Nomenclature.CIM10, "I251", "Cardiopathie artérioscléreuse", null),
            new NomenclatureEntry(Nomenclature.CIM10, "E119", "Diabète sucré de type 2, sans complication", null),
            new NomenclatureEntry(Nomenclature.CIM10, "I10", "Hypertension essentielle (primitive)", null));

    private static List<String> matchCim10(String answer) {
        return new LlmMatcher(new FakeLlmConnector(answer), Nomenclature.CIM10)
                .match("texte", CIM10_CANDIDATES)
                .stream()
                .map(NomenclatureEntry::code)
                .toList();
    }

    @Test
    void cim10ReturnsAllCodesInAnswerOrder() {
        assertEquals(List.of("I10", "I251", "E119"), matchCim10("I10\nI25.1\ne11.9"));
    }

    @Test
    void cim10DropsDuplicatesAndUnknownCodes() {
        assertEquals(List.of("I251", "E119"), matchCim10("I25.1 (DP)\nZ99.9\nI251\nE11.9"));
        assertEquals(List.of(), matchCim10("AUCUN"));
    }

    @Test
    void cim10CapsAtMaxCodes() {
        var many = java.util.stream.IntStream.range(0, Nomenclature.CIM10.maxCodes() + 5)
                .mapToObj(i -> new NomenclatureEntry(Nomenclature.CIM10, "A%02d".formatted(i), "x", null))
                .toList();
        String answer = many.stream().map(NomenclatureEntry::code).collect(java.util.stream.Collectors.joining("\n"));
        var result = new LlmMatcher(new FakeLlmConnector(answer), Nomenclature.CIM10).match("texte", many);
        assertEquals(many.subList(0, Nomenclature.CIM10.maxCodes()), result);
    }

    @Test
    void promptContainsTextAndCandidates() {
        var llm = new FakeLlmConnector("AUCUN");
        new LlmMatcher(llm, Nomenclature.CCAM).match("Angioplastie coronaire", CANDIDATES);
        assertTrue(llm.lastPrompt.contains("Angioplastie coronaire"));
        assertTrue(llm.lastPrompt.contains("DDAF006|Dilatation intraluminale d'un vaisseau coronaire"));
    }

    @Test
    void promptDependsOnNomenclature() {
        var ccam = new FakeLlmConnector("AUCUN");
        new LlmMatcher(ccam, Nomenclature.CCAM).match("texte", CANDIDATES);
        assertTrue(ccam.lastPrompt.contains("CCAM"));
        assertFalse(ccam.lastPrompt.contains("CIM-10"));

        var cim10 = new FakeLlmConnector("AUCUN");
        new LlmMatcher(cim10, Nomenclature.CIM10).match("Coronaropathie", CIM10_CANDIDATES);
        assertTrue(cim10.lastPrompt.contains("CIM-10"));
        assertFalse(cim10.lastPrompt.contains("diagnostic principal"), "no DP: the doctor chooses");
        assertTrue(cim10.lastPrompt.contains("Coronaropathie"));
        assertTrue(cim10.lastPrompt.contains("I251|Cardiopathie artérioscléreuse"));
        assertFalse(cim10.lastPrompt.contains("CCAM"));
    }
}
