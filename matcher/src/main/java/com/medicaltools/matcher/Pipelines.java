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
    // CCAM: итог всё равно обрезается до nomenclature.topK() в общем списке
    private static final int CCAM_TOP_K_PER_ITEM = 20;
    // CIM-10: столько кандидатов видит LLM для одного диагноза; правильный код по эмбеддингу бывает на 20–150-м месте
    private static final int CIM10_TOP_K_PER_ITEM = 60;

    // сколько кандидатов добавлять к ним по векторам синонимов (те, что по названию не попали).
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
        LlmMatcher matcher = new LlmMatcher(llm, nomenclature);
        return switch (nomenclature) {
            case CCAM -> new SinglePassPipeline(
                    new ExtractingRetriever(new ItemExtractor(llm, Prompts.CCAM_ACTS), byEmbedding, CCAM_TOP_K_PER_ITEM),
                    matcher, nomenclature.topK());
            case CIM10 -> choice == CodeChoice.DOCTOR
                    ? new SuggestingPipeline(new ItemExtractor(llm, Prompts.CIM10_PROBLEMS), byEmbedding,
                            SUGGESTIONS_PER_PROBLEM, dictionary)
                    : new PerItemPipeline(new ItemExtractor(llm, Prompts.CIM10_DIAGNOSES), byEmbedding, llm,
                            Prompts.CIM10_ITEM, nomenclature, CIM10_TOP_K_PER_ITEM,
                            new SinglePassPipeline(byEmbedding, matcher, nomenclature.topK()));
        };
    }
}
