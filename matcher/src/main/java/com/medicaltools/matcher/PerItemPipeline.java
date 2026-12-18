package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

// для каждой проблемы, выписанной из текста, — свои кандидаты и отдельный запрос к LLM за подходящими кодами
// (до CODES_PER_PROBLEM: врач выбирает сам, например S00.1 или S00.8 для гематомы орбито-височной области).
// В общем списке на все фразы у каждой оставалось 5–30 мест, а правильный код по эмбеддингу часто на 20–150-м.
// Ничего не выписано — один проход по всему тексту (fallback)
public class PerItemPipeline implements MatchingPipeline {

    private static final Logger log = LoggerFactory.getLogger(PerItemPipeline.class);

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

    static final int CODES_PER_PROBLEM = 3;

    @Override
    public List<Finding> match(String text) {
        List<String> items = extractor.extract(text);
        if (items.isEmpty()) return fallback.match(text);

        // код, уже предложенный для предыдущей проблемы, второй раз не показываем
        Set<String> shown = new HashSet<>();
        List<Finding> findings = new ArrayList<>();
        for (String item : items) {
            if (shown.size() >= nomenclature.maxCodes()) break;
            List<NomenclatureEntry> candidates = retriever.retrieve(item, perItemTopK);
            if (candidates.isEmpty()) continue;
            String answer = llm.complete(itemPrompt.formatted(text, item, LlmMatcher.candidateList(candidates))).text();
            List<NomenclatureEntry> codes = answerParser.parseAnswer(answer, candidates).stream()
                    .filter(e -> shown.add(e.code()))
                    .limit(CODES_PER_PROBLEM)
                    .toList();
            log.debug("Item: {} -> {}", item, codes.stream().map(NomenclatureEntry::code).toList());
            if (!codes.isEmpty()) findings.add(new Finding(item, codes));
        }
        return findings;
    }
}
