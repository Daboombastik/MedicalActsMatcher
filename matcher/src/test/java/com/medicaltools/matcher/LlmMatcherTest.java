package com.medicaltools.matcher;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class LlmMatcherTest {

    private static final List<NomenclatureEntry> CANDIDATES = List.of(
            new NomenclatureEntry(Nomenclature.CCAM, "DDAF006", "Dilatation intraluminale d'un vaisseau coronaire", null),
            new NomenclatureEntry(Nomenclature.CCAM, "DDPF002", "Désobstruction d'une occlusion coronaire", null));

    private static Optional<String> matchCode(String answer) {
        return new LlmMatcher(new FakeLlmConnector(answer), Nomenclature.CCAM)
                .match("texte", CANDIDATES)
                .map(NomenclatureEntry::code);
    }

    @Test
    void returnsCandidateNamedByModel() {
        assertEquals(Optional.of("DDPF002"), matchCode("DDPF002"));
        assertEquals(Optional.of("DDPF002"), matchCode("  Le code est : DDPF002.\n"));
    }

    @Test
    void acceptsLowercaseCode() {
        assertEquals(Optional.of("DDPF002"), matchCode("ddpf002"));
    }

    @Test
    void aucunMeansNoMatch() {
        assertEquals(Optional.empty(), matchCode("AUCUN"));
    }

    @Test
    void ignoresCodesOutsideCandidates() {
        assertEquals(Optional.empty(), matchCode("ZZZZ999"));
        assertEquals(Optional.of("DDAF006"), matchCode("ZZZZ999 ou DDAF006"));
        assertEquals(Optional.empty(), matchCode("je ne sais pas"));
    }

    @Test
    void promptContainsTextAndCandidates() {
        var llm = new FakeLlmConnector("AUCUN");
        new LlmMatcher(llm, Nomenclature.CCAM).match("Angioplastie coronaire", CANDIDATES);
        assertTrue(llm.lastPrompt.contains("Angioplastie coronaire"));
        assertTrue(llm.lastPrompt.contains("DDAF006|Dilatation intraluminale d'un vaisseau coronaire"));
    }
}
