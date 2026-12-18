package com.medicaltools.matcher;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SinglePassPipelineTest {

    @Test
    void passesRetrievedCandidatesToMatcher() {
        List<NomenclatureEntry> nomenclature = List.of(
                new NomenclatureEntry(Nomenclature.CCAM, "AAAA001", "un", new float[]{1, 0}),
                new NomenclatureEntry(Nomenclature.CCAM, "BBBB002", "deux", new float[]{0, 1}));
        var llm = new FakeLlmConnector("BBBB002");

        var pipeline = new SinglePassPipeline(
                new EmbeddingRetriever(new FakeEmbeddingConnector(0, 1), nomenclature),
                new LlmMatcher(llm, Nomenclature.CCAM),
                1);

        assertEquals(List.of("BBBB002"), Finding.allCodes(pipeline.match("texte")).stream().map(NomenclatureEntry::code).toList());
        assertTrue(llm.lastPrompt.contains("BBBB002|deux"));
        assertFalse(llm.lastPrompt.contains("AAAA001"), "only topK candidates reach the LLM");
    }

    @Test
    void skipsMatcherWhenNoCandidates() {
        var llm = new FakeLlmConnector("AAAA001");
        var pipeline = new SinglePassPipeline(new ScriptedRetriever(Map.of()), new LlmMatcher(llm, Nomenclature.CCAM), 5);
        assertEquals(List.of(), pipeline.match("texte"));
        assertNull(llm.lastPrompt);
    }
}
