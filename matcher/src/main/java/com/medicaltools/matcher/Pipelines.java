package com.medicaltools.matcher;

import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.prompt.Prompts;

import java.util.List;

// сборка LLM-пайплайна под номенклатуру: matcher Main и web собирают его одинаково.
// Обе номенклатуры: LLM выписывает, что искать (акты / диагнозы) → поиск по каждой фразе → LLM выбирает коды
public final class Pipelines {

    private Pipelines() {}

    // сколько кандидатов искать на каждую выписанную фразу; итог всё равно обрезается до nomenclature.topK().
    // CIM-10: I251 для "Maladie coronarienne ischémique" на bge-m3 был 12-м из 40 тыс., 10 не хватало
    static int topKPerItem(Nomenclature nomenclature) {
        return switch (nomenclature) {
            case CCAM -> 20;
            case CIM10 -> 30;
        };
    }

    // entries — записи этой номенклатуры с эмбеддингами (NomenclatureDbConnector.findWithEmbedding)
    public static MatchingPipeline llm(Nomenclature nomenclature, LlmConnector llm,
                                       EmbeddingConnector embedding, List<NomenclatureEntry> entries) {
        CandidateRetriever retriever = new ExtractingRetriever(
                llm, Prompts.extractionFor(nomenclature),
                new EmbeddingRetriever(embedding, entries),
                topKPerItem(nomenclature));
        return new MatchingPipeline(retriever, new LlmMatcher(llm, nomenclature), nomenclature.topK());
    }
}
