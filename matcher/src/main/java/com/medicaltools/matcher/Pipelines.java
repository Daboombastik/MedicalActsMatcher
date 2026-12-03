package com.medicaltools.matcher;

import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

// сборка LLM-пайплайна под номенклатуру: matcher Main и web собирают его одинаково
public final class Pipelines {

    // сколько кандидатов искать на каждый выписанный диагноз CIM-10; итог всё равно обрезается до topK
    static final int CIM10_TOP_K_PER_DIAGNOSIS = 10;

    private Pipelines() {}

    // entries — записи этой номенклатуры с эмбеддингами (NomenclatureDbConnector.findWithEmbedding)
    public static MatchingPipeline llm(Nomenclature nomenclature, LlmConnector llm,
                                       EmbeddingConnector embedding, List<NomenclatureEntry> entries) {
        CandidateRetriever retriever = new EmbeddingRetriever(embedding, entries);
        if (nomenclature == Nomenclature.CIM10) {
            retriever = new DiagnosisExtractingRetriever(llm, retriever, CIM10_TOP_K_PER_DIAGNOSIS);
        }
        return new MatchingPipeline(retriever, new LlmMatcher(llm, nomenclature), nomenclature.topK());
    }
}
