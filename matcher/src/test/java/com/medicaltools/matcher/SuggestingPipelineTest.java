package com.medicaltools.matcher;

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

        var result = new SuggestingPipeline(new ItemExtractor(llm, "extract %s"), retriever, 2, TermDictionary.empty()).match("cr");

        assertEquals(List.of("Hématome orbito-temporal=S001,S008", "Douleur généralisée=R529", "Céphalée=S008,R51"),
                groups(result), "perProblem candidates each; a code may repeat across problems; empty problems left out");
        assertEquals("extract cr", llm.lastPrompt, "the LLM is called only once, to extract problems");
    }

    @Test
    void searchesAndShowsClassificationTerm() {
        var retriever = new ScriptedRetriever(Map.of(
                "Contusion de la région péri-oculaire", List.of(e("S001")),
                "Douleur", List.of(e("R529"))));
        var llm = new FakeLlmConnector("hématome orbitaire droit | Contusion de la région péri-oculaire\nDouleur");

        var result = new SuggestingPipeline(new ItemExtractor(llm, "%s"), retriever, 5, TermDictionary.empty()).match("cr");

        assertEquals(List.of("Contusion de la région péri-oculaire=S001", "Douleur=R529"), groups(result),
                "part after | is both shown and searched; a line without | is used as is");
    }

    @Test
    void appliesDictionaryToTextAndProblemsWithoutDuplicates() {
        var dictionary = TermDictionary.parse(List.of(
                "[texte]", "FA\tfibrillation auriculaire",
                "[problèmes]", "fibrillation atriale\tfibrillation auriculaire"));
        var llm = new FakeLlmConnector("FA | fibrillation atriale\nfibrillation auriculaire\nchute | AUCUN");
        var pipeline = new SuggestingPipeline(new ItemExtractor(llm, "%s"), new ScriptedRetriever(Map.of()), 5,
                dictionary);

        assertEquals(List.of("Fibrillation auriculaire", "Chute"), pipeline.problems("sous eliquis pour une FA"));
        assertEquals(List.of(new SuggestingPipeline.Extracted("Fibrillation auriculaire", "FA"),
                        new SuggestingPipeline.Extracted("Chute", "chute")),
                pipeline.extract("sous eliquis pour une FA").problems(), "a duplicate keeps the first source phrase");
        assertEquals("sous eliquis pour une fibrillation auriculaire", llm.lastPrompt, "abbreviation expanded for the LLM");
    }

    @Test
    void searchIsWithoutLlmAndSkipsBlankLines() {
        var retriever = new ScriptedRetriever(Map.of("Céphalée", List.of(e("R51"))));
        var llm = new FakeLlmConnector("never");
        var findings = new SuggestingPipeline(new ItemExtractor(llm, "%s"), retriever, 5, TermDictionary.empty())
                .search(List.of(" Céphalée ", "", "Inconnu"));

        assertEquals(List.of("Céphalée=R51"), groups(findings));
        assertNull(llm.lastPrompt);
    }

    @Test
    void clipsParagraphInsteadOfProblem() {
        var llm = new FakeLlmConnector("Douleur\n" + "x".repeat(1000));
        var problems = new SuggestingPipeline(new ItemExtractor(llm, "%s"), new ScriptedRetriever(Map.of()), 5, TermDictionary.empty()).problems("cr");
        assertEquals(List.of(7, SuggestingPipeline.MAX_PROBLEM_LENGTH), problems.stream().map(String::length).toList());
    }

    @Test
    void parsesProblemLine() {
        assertEquals("Fibrillation atriale", SuggestingPipeline.query(" FA |  Fibrillation atriale "));
        assertEquals("FA", SuggestingPipeline.query("FA |"));
        assertEquals("sous eliquis pour une FA", SuggestingPipeline.query("sous eliquis pour une FA | AUCUN"),
                "AUCUN is not a query");
        assertEquals("Fibrillation", SuggestingPipeline.query("| Fibrillation"));
        assertEquals("Douleur", SuggestingPipeline.query(" Douleur "));
    }

    @Test
    void fallsBackToWholeTextWithoutProblem() {
        var retriever = new ScriptedRetriever(Map.of("cr", List.of(e("R69"))));
        var result = new SuggestingPipeline(new ItemExtractor(new FakeLlmConnector("AUCUN"), "%s"), retriever, 5, TermDictionary.empty())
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
