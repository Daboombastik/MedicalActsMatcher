package com.medicaltools.matcher;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExtractingRetrieverTest {

    private static final String PROMPT = "Liste ce qu'il faut chercher dans : <texte>%s</texte>";

    private static NomenclatureEntry e(String code) {
        return new NomenclatureEntry(Nomenclature.CIM10, code, code, null);
    }

    private static List<String> codes(List<NomenclatureEntry> entries) {
        return entries.stream().map(NomenclatureEntry::code).toList();
    }

    // поиск-заглушка: на каждый запрос — свой заранее заданный список; запоминает запросы
    private static final class ScriptedRetriever implements CandidateRetriever {
        final Map<String, List<NomenclatureEntry>> byQuery;
        final List<String> queries = new ArrayList<>();

        ScriptedRetriever(Map<String, List<NomenclatureEntry>> byQuery) {
            this.byQuery = byQuery;
        }

        @Override
        public List<NomenclatureEntry> retrieve(String text, int topK) {
            queries.add(text);
            return byQuery.getOrDefault(text, List.of()).stream().limit(topK).toList();
        }
    }

    @Test
    void parsesOneDiagnosisPerLineWithoutListMarkers() {
        assertEquals(List.of("Cardiopathie ischémique chronique", "Diabète sucré de type 2", "Hypertension"),
                ExtractingRetriever.parseItems(
                        "- Cardiopathie ischémique chronique\n\n2) Diabète sucré de type 2\n• Hypertension\n- Hypertension"));
        assertEquals(List.of("Maladie coronarienne ischémique", "Diabète"),
                ExtractingRetriever.parseItems("Maladie coronarienne ischémique (ICD-10: I25.10)\nDiabète (CIM-10 E11)"));
        assertEquals(List.of("Angioplastie coronaire avec stent"),
                ExtractingRetriever.parseItems("1. Angioplastie coronaire avec stent (CCAM DDAF006)"));
        assertEquals(List.of("Occlusion coronaire", "Hépatite (chronique)"),
                ExtractingRetriever.parseItems("Occlusion coronaire (I25.510)\nHépatite (chronique)"));
        assertEquals(List.of(), ExtractingRetriever.parseItems("AUCUN"));
        assertEquals(List.of(), ExtractingRetriever.parseItems("aucun diagnostic.\n"));
    }

    @Test
    void capsNumberOfDiagnoses() {
        String many = String.join("\n", java.util.stream.IntStream.range(0, 20).mapToObj(i -> "diag " + i).toList());
        assertEquals(ExtractingRetriever.MAX_ITEMS, ExtractingRetriever.parseItems(many).size());
    }

    @Test
    void interleavesCandidatesOfAllDiagnosesWithoutDuplicates() {
        var merged = ExtractingRetriever.interleave(List.of(
                List.of(e("I251"), e("I259"), e("I250")),
                List.of(e("E119"), e("I251"), e("E118"))), 10);
        assertEquals(List.of("I251", "E119", "I259", "I250", "E118"), codes(merged));
    }

    @Test
    void interleaveRespectsTopK() {
        var merged = ExtractingRetriever.interleave(List.of(
                List.of(e("A01"), e("A02"), e("A03")),
                List.of(e("B01"), e("B02"))), 3);
        assertEquals(List.of("A01", "B01", "A02"), codes(merged));
    }

    @Test
    void searchesEachExtractedDiagnosisSeparately() {
        var inner = new ScriptedRetriever(Map.of(
                "Cardiopathie ischémique chronique", List.of(e("I251"), e("I259")),
                "Diabète sucré de type 2", List.of(e("E119"))));
        var llm = new FakeLlmConnector("Cardiopathie ischémique chronique\nDiabète sucré de type 2");

        var result = new ExtractingRetriever(llm, PROMPT, inner, 5).retrieve("compte rendu", 40);

        assertEquals(List.of("I251", "E119", "I259"), codes(result));
        assertEquals(List.of("Cardiopathie ischémique chronique", "Diabète sucré de type 2"), inner.queries);
        assertEquals(PROMPT.formatted("compte rendu"), llm.lastPrompt, "the given extraction prompt is used");
    }

    @Test
    void fallsBackToWholeTextWhenNothingExtracted() {
        var inner = new ScriptedRetriever(Map.of("compte rendu", List.of(e("R69"))));
        var result = new ExtractingRetriever(new FakeLlmConnector("AUCUN"), PROMPT, inner, 5)
                .retrieve("compte rendu", 40);
        assertEquals(List.of("R69"), codes(result));
        assertEquals(List.of("compte rendu"), inner.queries);
    }
}
