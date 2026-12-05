package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SuggestingPipelineTest {

    private static NomenclatureEntry e(String code) {
        return new NomenclatureEntry(Nomenclature.CIM10, code, "libellé " + code, null);
    }

    private static List<String> groups(List<Finding> findings) {
        return findings.stream()
                .map(f -> f.problem() + "=" + String.join(",", f.codes().stream().map(NomenclatureEntry::code).toList()))
                .toList();
    }

    @Test
    void showsCandidatesOfEachProblemWithoutAskingLlmToChoose() {
        var retriever = new ScriptedRetriever(Map.of(
                "Hématome orbito-temporal", List.of(e("S001"), e("S008"), e("S065")),
                "Douleur généralisée", List.of(e("R529")),
                "Céphalée", List.of(e("S008"), e("R51")),
                "Rien", List.of()));
        var llm = new FakeLlmConnector("Hématome orbito-temporal\nDouleur généralisée\nCéphalée\nRien");

        var result = new SuggestingPipeline(new ItemExtractor(llm, "extract %s"), retriever, 2).match("cr");

        assertEquals(List.of("Hématome orbito-temporal=S001,S008", "Douleur généralisée=R529", "Céphalée=S008,R51"),
                groups(result), "perProblem candidates each; a code may repeat across problems; empty problems left out");
        assertEquals("extract cr", llm.lastPrompt, "the LLM is called only once, to extract problems");
    }

    @Test
    void searchesByRewrittenProblemButShowsOriginal() {
        var retriever = new ScriptedRetriever(Map.of(
                "Contusion de la région orbitaire", List.of(e("S001")),
                "FA", List.of(e("I489"))));
        LlmConnector llm = prompt -> {
            if (prompt.startsWith("extract")) return "Hématome orbitaire\nFA";
            return prompt.endsWith("Hématome orbitaire") ? "Contusion de la région orbitaire\nexplication" : "AUCUN";
        };

        var result = new SuggestingPipeline(new ItemExtractor(llm, "extract %s"), retriever, 5, llm, "%s|%s").match("cr");

        assertEquals(List.of("Hématome orbitaire=S001", "FA=I489"), groups(result),
                "first line of the rewrite is the query; AUCUN keeps the original phrase; the doctor sees the original");
        assertEquals(List.of("Contusion de la région orbitaire", "FA"), retriever.queries);
    }

    @Test
    void emptyRewriteKeepsProblem() {
        assertEquals("Diabète", SuggestingPipeline.parseRewrite("\n  \n", "Diabète"));
        assertEquals("Diabète de type 2", SuggestingPipeline.parseRewrite("  Diabète de type 2  \n", "Diabète"));
    }

    @Test
    void fallsBackToWholeTextWithoutProblem() {
        var retriever = new ScriptedRetriever(Map.of("cr", List.of(e("R69"))));
        var result = new SuggestingPipeline(new ItemExtractor(new FakeLlmConnector("AUCUN"), "%s"), retriever, 5)
                .match("cr");
        assertEquals(List.of("null=R69"), groups(result));
    }

    @Test
    void codeChoiceParsesIgnoringCase() {
        assertEquals(CodeChoice.DOCTOR, CodeChoice.parse(" Doctor "));
        assertEquals(CodeChoice.LLM, CodeChoice.parse("llm"));
        var e = assertThrows(IllegalArgumentException.class, () -> CodeChoice.parse("nurse"));
        assertTrue(e.getMessage().contains("doctor"), e.getMessage());
    }
}
