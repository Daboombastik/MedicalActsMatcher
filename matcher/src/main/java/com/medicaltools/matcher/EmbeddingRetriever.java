package com.medicaltools.matcher;

import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.vector.Vectors;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public class EmbeddingRetriever implements CandidateRetriever {

    private final EmbeddingConnector embedding;
    private final List<NomenclatureEntry> nomenclature;

    // nomenclature — записи с уже посчитанными эмбеддингами (NomenclatureDbConnector.findWithEmbedding)
    public EmbeddingRetriever(EmbeddingConnector embedding, List<NomenclatureEntry> nomenclature) {
        this.embedding = embedding;
        this.nomenclature = nomenclature.stream()
                .filter(e -> Objects.nonNull(e.embedding()))
                .toList();
    }

    @Override
    public List<NomenclatureEntry> retrieve(String text, int topK) {
        float[] docVector = embedding.embed(text);

        return nomenclature.stream()
                .map(e -> Map.entry(e, Vectors.cosineSimilarity(docVector, e.embedding())))
                .sorted(Map.Entry.<NomenclatureEntry, Double>comparingByValue().reversed())
                .limit(topK)
                .peek(e -> System.out.printf("  %.3f | %s | %s%n",
                        e.getValue(), e.getKey().code(), e.getKey().name()))
                .map(e -> new NomenclatureEntry(e.getKey().nomenclature(), e.getKey().code(), e.getKey().name(),
                        e.getKey().synonyms(), null))
                .toList();
    }
}
