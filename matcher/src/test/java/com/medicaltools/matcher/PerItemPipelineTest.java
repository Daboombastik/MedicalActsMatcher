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

    private static List<String> codes(List<NomenclatureEntry> entries) {
        return entries.stream().map(NomenclatureEntry::code).toList();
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
        public String complete(String prompt) {
            prompts.add(prompt);
            return prompts.size() == 1 ? extraction : answers.apply(prompt);
        }
    }

    private static PerItemPipeline pipeline(ScriptedLlm llm, CandidateRetriever retriever, MatchingPipeline fallback) {
        return new PerItemPipeline(new ItemExtractor(llm, "extract %s"), retriever, llm, ITEM_PROMPT,
                Nomenclature.CIM10, 50, fallback);
    }

    private static final MatchingPipeline NO_FALLBACK = text -> { throw new AssertionError("fallback not expected"); };

    @Test
    void choosesOneCodePerItemAmongItsOwnCandidatesInItemOrder() {
        var retriever = new ScriptedRetriever(Map.of(
                "Cardiopathie ischémique", List.of(e("I259"), e("I251")),
                "Diabète de type 2", List.of(e("E1190"), e("E1120"))));
        var llm = new ScriptedLlm("Cardiopathie ischémique\nDiabète de type 2",
                prompt -> prompt.contains("##Cardiopathie") ? "I25.1" : "E11.20\nE11.90");

        var result = pipeline(llm, retriever, NO_FALLBACK).match("compte rendu");

        assertEquals(List.of("I251", "E1120"), codes(result), "one code per item, item order kept");
        assertEquals(List.of("Cardiopathie ischémique", "Diabète de type 2"), retriever.queries);
        assertTrue(llm.prompts.get(1).startsWith("compte rendu##Cardiopathie ischémique##"), "document and item in prompt");
        assertFalse(llm.prompts.get(1).contains("E1120"), "only this item's candidates");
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

        assertEquals(List.of("I251"), codes(pipeline(llm, retriever, NO_FALLBACK).match("cr")));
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
        MatchingPipeline fallback = text -> List.of(e("R69"));
        assertEquals(List.of("R69"), codes(pipeline(llm, new ScriptedRetriever(Map.of()), fallback).match("cr")));
    }
}
