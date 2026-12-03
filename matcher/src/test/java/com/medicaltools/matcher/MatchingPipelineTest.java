package com.medicaltools.matcher;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class MatchingPipelineTest {

    @Test
    void passesRetrievedCandidatesToMatcher() {
        List<NomenclatureEntry> nomenclature = List.of(
                new NomenclatureEntry(Nomenclature.CCAM, "AAAA001", "un", new float[]{1, 0}),
                new NomenclatureEntry(Nomenclature.CCAM, "BBBB002", "deux", new float[]{0, 1}));
        var llm = new FakeLlmConnector("BBBB002");

        var pipeline = new MatchingPipeline(
                new EmbeddingRetriever(new FakeEmbeddingConnector(0, 1), nomenclature),
                new LlmMatcher(llm, Nomenclature.CCAM),
                1);

        assertEquals(Optional.of("BBBB002"), pipeline.match("texte").map(NomenclatureEntry::code));
        assertTrue(llm.lastPrompt.contains("BBBB002|deux"));
        assertFalse(llm.lastPrompt.contains("AAAA001"), "only topK candidates reach the LLM");
    }

    @Test
    void skipsMatcherWhenNoCandidates() {
        var llm = new FakeLlmConnector("AAAA001");
        var pipeline = new MatchingPipeline(new TokenOverlapRetriever(List.of()), new LlmMatcher(llm, Nomenclature.CCAM), 5);
        assertEquals(Optional.empty(), pipeline.match("texte"));
        assertNull(llm.lastPrompt);
    }
}
