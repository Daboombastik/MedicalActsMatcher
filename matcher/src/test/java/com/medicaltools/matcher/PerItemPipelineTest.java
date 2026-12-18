package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class PerItemPipelineTest {

    // промпт выбора: "<diag>|<candidates>", чтобы заглушка LLM видела, о какой фразе спрашивают
    private static final String ITEM_PROMPT = "%s##%s##%s";

    private static NomenclatureEntry e(String code) {
        return new NomenclatureEntry(Nomenclature.CIM10, code, "libellé " + code, null);
    }

    private static List<String> codes(List<Finding> findings) {
        return Finding.allCodes(findings).stream().map(NomenclatureEntry::code).toList();
    }

    // "проблема=код,код" — чтобы проверять и группировку, и порядок
    private static List<String> groups(List<Finding> findings) {
        return findings.stream()
                .map(f -> f.problem() + "=" + String.join(",", f.codes().stream().map(NomenclatureEntry::code).toList()))
                .toList();
    }

    // первый запрос — извлечение, дальше ответ зависит от промпта
    private static final class ScriptedLlm implements LlmConnector {
        final String extraction;
        final Function<String, String> answers;
        final List<String> prompts = new ArrayList<>();

        ScriptedLlm(String extraction, Function<String, String> answers) {
            this.extraction = extraction;
            this.answers = answers;
        }

        @Override
        public Answer complete(String prompt) {
            prompts.add(prompt);
            return Answer.of(prompts.size() == 1 ? extraction : answers.apply(prompt));
        }
    }

    private static PerItemPipeline pipeline(ScriptedLlm llm, CandidateRetriever retriever, MatchingPipeline fallback) {
        return new PerItemPipeline(new ItemExtractor(llm, "extract %s"), retriever, llm, ITEM_PROMPT,
                Nomenclature.CIM10, 50, fallback);
    }

    private static final MatchingPipeline NO_FALLBACK = text -> { throw new AssertionError("fallback not expected"); };

    @Test
    void suggestsCodesPerProblemAmongItsOwnCandidates() {
        var retriever = new ScriptedRetriever(Map.of(
                "Hématome orbito-temporal", List.of(e("S001"), e("S008"), e("S065")),
                "Douleur généralisée", List.of(e("R529"), e("R520"))));
        var llm = new ScriptedLlm("Hématome orbito-temporal\nDouleur généralisée",
                prompt -> prompt.contains("##Hématome") ? "S00.1\nS00.8" : "R52.9");

        var result = pipeline(llm, retriever, NO_FALLBACK).match("compte rendu");

        assertEquals(List.of("Hématome orbito-temporal=S001,S008", "Douleur généralisée=R529"), groups(result),
                "several codes per problem, problems in text order");
        assertEquals(List.of("Hématome orbito-temporal", "Douleur généralisée"), retriever.queries);
        assertTrue(llm.prompts.get(1).startsWith("compte rendu##Hématome orbito-temporal##"), "document and problem in prompt");
        assertFalse(llm.prompts.get(1).contains("R529"), "only this problem's candidates");
    }

    @Test
    void capsCodesPerProblem() {
        var retriever = new ScriptedRetriever(Map.of("Chute", List.of(e("W170"), e("W110"), e("W140"), e("W179"))));
        var llm = new ScriptedLlm("Chute", prompt -> "W17.0\nW11.0\nW14.0\nW17.9");
        assertEquals(PerItemPipeline.CODES_PER_PROBLEM, codes(pipeline(llm, retriever, NO_FALLBACK).match("cr")).size());
    }

    @Test
    void skipsItemsWithoutMatchAndDuplicateCodes() {
        var retriever = new ScriptedRetriever(Map.of(
                "Coronaropathie", List.of(e("I251")),
                "Athérome coronaire", List.of(e("I251")),
                "Fatigue", List.of(e("R53")),
                "Rien", List.of()));
        var llm = new ScriptedLlm("Coronaropathie\nAthérome coronaire\nFatigue\nRien",
                prompt -> prompt.contains("##Fatigue") ? "AUCUN" : "I251");

        assertEquals(List.of("Coronaropathie=I251"), groups(pipeline(llm, retriever, NO_FALLBACK).match("cr")),
                "a code already suggested is not repeated; problems without codes are left out");
        assertEquals(4, llm.prompts.size(), "extraction + 3 items; no LLM call for an item without candidates");
    }

    @Test
    void codeOutsideItemCandidatesIsIgnored() {
        var retriever = new ScriptedRetriever(Map.of("Diabète", List.of(e("E119"))));
        var llm = new ScriptedLlm("Diabète", prompt -> "E1120");
        assertEquals(List.of(), pipeline(llm, retriever, NO_FALLBACK).match("cr"));
    }

    @Test
    void fallsBackWhenNothingExtracted() {
        var llm = new ScriptedLlm("AUCUN", prompt -> { throw new AssertionError(); });
        MatchingPipeline fallback = text -> List.of(new Finding(null, List.of(e("R69"))));
        assertEquals(List.of("R69"), codes(pipeline(llm, new ScriptedRetriever(Map.of()), fallback).match("cr")));
    }
}
