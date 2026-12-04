package com.medicaltools.matcher;

import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.prompt.Prompts;

import java.util.List;
import java.util.Map;

// сборка LLM-пайплайна под номенклатуру: matcher Main и web собирают его одинаково.
// Обе начинают с того, что LLM выписывает, что искать (акты / диагнозы):
//   CCAM (один код)       — кандидаты всех фраз в общий список → один запрос за кодом;
//   CIM-10 (DP + 0..N DAS) — по каждой фразе свои кандидаты и свой запрос за кодом (PerItemPipeline)
public final class Pipelines {

    private Pipelines() {}

    // сколько кандидатов искать на каждую выписанную фразу.
    // CCAM: итог всё равно обрезается до nomenclature.topK() в общем списке.
    // CIM-10: столько кандидатов видит LLM для одного диагноза; правильный код по эмбеддингу бывает на 20–150-м месте
    static int topKPerItem(Nomenclature nomenclature) {
        return switch (nomenclature) {
            case CCAM -> 20;
            case CIM10 -> 60;
        };
    }

    // сколько кандидатов добавлять к topKPerItem по векторам синонимов (те, что по названию не попали).
    // I10 по "Hypertension artérielle": по названию 63-й, по синониму 1-й
    public static final int SYNONYM_TOP_K = 20;

    // entries — записи этой номенклатуры с эмбеддингами (NomenclatureDbConnector.findWithEmbedding),
    // synonymVectors — векторы их синонимов (findSynonymEmbeddings; пусто — поиск только по названию)
    public static MatchingPipeline llm(Nomenclature nomenclature, LlmConnector llm, EmbeddingConnector embedding,
                                       List<NomenclatureEntry> entries, Map<String, List<float[]>> synonymVectors) {
        return llm(nomenclature, llm, new EmbeddingRetriever(embedding, entries, synonymVectors, SYNONYM_TOP_K));
    }

    // то же с готовым поиском по эмбеддингам (EvalMain оборачивает его, чтобы видеть кандидатов)
    public static MatchingPipeline llm(Nomenclature nomenclature, LlmConnector llm, CandidateRetriever byEmbedding) {
        ItemExtractor extractor = new ItemExtractor(llm, Prompts.extractionFor(nomenclature));
        LlmMatcher matcher = new LlmMatcher(llm, nomenclature);
        return switch (nomenclature) {
            case CCAM -> new SinglePassPipeline(
                    new ExtractingRetriever(extractor, byEmbedding, topKPerItem(nomenclature)),
                    matcher, nomenclature.topK());
            case CIM10 -> new PerItemPipeline(
                    extractor, byEmbedding, llm, Prompts.CIM10_ITEM, nomenclature, topKPerItem(nomenclature),
                    new SinglePassPipeline(byEmbedding, matcher, nomenclature.topK()));
        };
    }
}
