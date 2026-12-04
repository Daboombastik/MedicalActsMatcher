package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// для каждой выписанной фразы (диагноза) — свои кандидаты и отдельный запрос к LLM за одним кодом.
// В общем списке на все фразы у каждой оставалось 5–30 мест, а правильный код по эмбеддингу часто на 20–150-м.
// Порядок кодов = порядок фраз (главная первой → DP). Ничего не выписано — один проход по всему тексту (fallback)
public class PerItemPipeline implements MatchingPipeline {

    private final ItemExtractor extractor;
    private final CandidateRetriever retriever;
    private final LlmConnector llm;
    private final String itemPrompt;
    private final LlmMatcher answerParser;
    private final Nomenclature nomenclature;
    private final int perItemTopK;
    private final MatchingPipeline fallback;

    // itemPrompt — с тремя %s: текст документа, фраза, кандидаты (Prompts.CIM10_ITEM)
    public PerItemPipeline(ItemExtractor extractor, CandidateRetriever retriever, LlmConnector llm, String itemPrompt,
                           Nomenclature nomenclature, int perItemTopK, MatchingPipeline fallback) {
        this.extractor = extractor;
        this.retriever = retriever;
        this.llm = llm;
        this.itemPrompt = itemPrompt;
        this.answerParser = new LlmMatcher(llm, nomenclature);
        this.nomenclature = nomenclature;
        this.perItemTopK = perItemTopK;
        this.fallback = fallback;
    }

    @Override
    public List<NomenclatureEntry> match(String text) {
        List<String> items = extractor.extract(text);
        if (items.isEmpty()) return fallback.match(text);

        // по коду без повторов: две фразы могут дать один код (синонимы одного диагноза)
        Map<String, NomenclatureEntry> codes = new LinkedHashMap<>();
        for (String item : items) {
            if (codes.size() >= nomenclature.maxCodes()) break;
            List<NomenclatureEntry> candidates = retriever.retrieve(item, perItemTopK);
            if (candidates.isEmpty()) continue;
            String prompt = itemPrompt.formatted(text, item, LlmMatcher.candidateList(candidates));
            String answer = llm.complete(prompt);
            List<NomenclatureEntry> chosen = answerParser.parseAnswer(answer, candidates);
            System.out.println("ITEM: " + item + " -> " + chosen.stream().map(NomenclatureEntry::code).toList());
            if (!chosen.isEmpty()) codes.putIfAbsent(chosen.getFirst().code(), chosen.getFirst());
        }
        return List.copyOf(codes.values());
    }
}
