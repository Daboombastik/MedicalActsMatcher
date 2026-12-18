package com.medicaltools.matcher;

import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.prompt.Prompts;

import java.util.List;
import java.util.Map;

// сборка пайплайна под номенклатуру: matcher Main, web и EvalMain собирают его одинаково.
// Все начинают с того, что LLM выписывает, что искать (акты / проблемы):
//   CCAM (один код) — кандидаты всех фраз в общий список → один запрос за кодом;
//   CIM-10          — по каждой проблеме свои кандидаты; выбирает врач (SuggestingPipeline)
//                     или LLM (PerItemPipeline), см. CodeChoice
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

    // CIM-10 при выборе врачом: сколько кандидатов показать на каждую проблему
    public static final int SUGGESTIONS_PER_PROBLEM = 8;

    // поиск под номенклатуру и режим выбора: врачу — короткий список по смыслу и по словам вместе (HybridRetriever),
    // LLM — длинный список по эмбеддингам (по названию + добавки по синонимам).
    // entries — записи с эмбеддингами (findWithEmbedding), synonymVectors — векторы синонимов (findSynonymEmbeddings)
    public static CandidateRetriever retriever(Nomenclature nomenclature, CodeChoice choice, EmbeddingConnector embedding,
                                               List<NomenclatureEntry> entries,
                                               Map<String, List<float[]>> synonymVectors) {
        return nomenclature == Nomenclature.CIM10 && choice == CodeChoice.DOCTOR
                ? new HybridRetriever(EmbeddingRetriever.bestOf(embedding, entries, synonymVectors),
                        new LexicalIndex(entries))
                : new EmbeddingRetriever(embedding, entries, synonymVectors, SYNONYM_TOP_K);
    }

    // dictionary — словарь "как пишет врач → как в CIM-10" для режима врача (TermDictionary)
    public static MatchingPipeline llm(Nomenclature nomenclature, CodeChoice choice, LlmConnector llm,
                                       EmbeddingConnector embedding, List<NomenclatureEntry> entries,
                                       Map<String, List<float[]>> synonymVectors, TermDictionary dictionary) {
        return llm(nomenclature, choice, llm, retriever(nomenclature, choice, embedding, entries, synonymVectors),
                dictionary);
    }

    // то же с готовым поиском (EvalMain оборачивает его, чтобы видеть кандидатов)
    public static MatchingPipeline llm(Nomenclature nomenclature, CodeChoice choice, LlmConnector llm,
                                       CandidateRetriever byEmbedding, TermDictionary dictionary) {
        ItemExtractor extractor = new ItemExtractor(llm, Prompts.extractionFor(nomenclature));
        ItemExtractor problemsForSearch = new ItemExtractor(llm, Prompts.CIM10_PROBLEMS);
        LlmMatcher matcher = new LlmMatcher(llm, nomenclature);
        return switch (nomenclature) {
            case CCAM -> new SinglePassPipeline(
                    new ExtractingRetriever(extractor, byEmbedding, topKPerItem(nomenclature)),
                    matcher, nomenclature.topK());
            case CIM10 -> choice == CodeChoice.DOCTOR
                    ? new SuggestingPipeline(problemsForSearch, byEmbedding, SUGGESTIONS_PER_PROBLEM, dictionary)
                    : new PerItemPipeline(
                            extractor, byEmbedding, llm, Prompts.CIM10_ITEM, nomenclature, topKPerItem(nomenclature),
                            new SinglePassPipeline(byEmbedding, matcher, nomenclature.topK()));
        };
    }
}
