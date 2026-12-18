package com.medicaltools.matcher;

import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.vector.Vectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.ToDoubleFunction;
import java.util.stream.Stream;

// кандидаты по сходству эмбеддингов. Два режима:
//   по умолчанию — topK лучших по названию, плюс до synonymTopK лучших по синонимам (максимум по векторам синонимов
//                  кода), которых среди них ещё нет: длинный список для LLM;
//   bestOf       — один общий рейтинг по лучшему из сходства с названием и с синонимами: короткий список для врача.
// Синонимы отдельно, а не в одном векторе с названием: склеенный текст размывал вектор (I25.1 c 12-го места на 1126-е),
// а отдельный вектор синонима "Hypertension (artérielle)" ставит I10 первым по "Hypertension artérielle" (по названию — 63-й)
public class EmbeddingRetriever implements CandidateRetriever {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingRetriever.class);

    private final EmbeddingConnector embedding;
    private final List<NomenclatureEntry> nomenclature;
    private final Map<String, List<float[]>> synonymVectors;
    private final int synonymTopK;
    private final boolean bestOf;

    // nomenclature — записи с уже посчитанными эмбеддингами (NomenclatureDbConnector.findWithEmbedding)
    public EmbeddingRetriever(EmbeddingConnector embedding, List<NomenclatureEntry> nomenclature) {
        this(embedding, nomenclature, Map.of(), 0);
    }

    // synonymVectors — код → векторы его синонимов (NomenclatureDbConnector.findSynonymEmbeddings)
    public EmbeddingRetriever(EmbeddingConnector embedding, List<NomenclatureEntry> nomenclature,
                              Map<String, List<float[]>> synonymVectors, int synonymTopK) {
        this(embedding, nomenclature, synonymVectors, synonymTopK, false);
    }

    // один рейтинг по max(название, синонимы): topK — ровно столько, сколько показать
    public static EmbeddingRetriever bestOf(EmbeddingConnector embedding, List<NomenclatureEntry> nomenclature,
                                            Map<String, List<float[]>> synonymVectors) {
        return new EmbeddingRetriever(embedding, nomenclature, synonymVectors, 0, true);
    }

    private EmbeddingRetriever(EmbeddingConnector embedding, List<NomenclatureEntry> nomenclature,
                               Map<String, List<float[]>> synonymVectors, int synonymTopK, boolean bestOf) {
        this.bestOf = bestOf;
        this.embedding = embedding;
        this.nomenclature = nomenclature.stream()
                .filter(e -> Objects.nonNull(e.embedding()))
                .toList();
        this.synonymVectors = Map.copyOf(synonymVectors);
        this.synonymTopK = synonymTopK;
    }

    @Override
    public List<NomenclatureEntry> retrieve(String text, int topK) {
        float[] query = embedding.embed(text);

        Map<String, NomenclatureEntry> result = new LinkedHashMap<>();
        if (bestOf) {
            ranked(e -> Math.max(Vectors.cosineSimilarity(query, e.embedding()), bestSynonymScore(query, e.code())),
                    nomenclature)
                    .limit(topK)
                    .forEach(e -> add(result, e, ""));
            return List.copyOf(result.values());
        }
        ranked(e -> Vectors.cosineSimilarity(query, e.embedding()), nomenclature)
                .limit(topK)
                .forEach(e -> add(result, e, ""));
        if (synonymTopK > 0) {
            List<NomenclatureEntry> withSynonyms = nomenclature.stream()
                    .filter(e -> synonymVectors.containsKey(e.code()))
                    .toList();
            ranked(e -> bestSynonymScore(query, e.code()), withSynonyms)
                    .filter(e -> !result.containsKey(e.getKey().code()))
                    .limit(synonymTopK)
                    .forEach(e -> add(result, e, "syn "));
        }
        return List.copyOf(result.values());
    }

    private static Stream<Map.Entry<NomenclatureEntry, Double>> ranked(
            ToDoubleFunction<NomenclatureEntry> score, List<NomenclatureEntry> entries) {
        return entries.parallelStream()   // ~60 тыс. векторов на запрос: 110 мс в одном потоке, ~20 на 10 ядрах
                .map(e -> Map.entry(e, score.applyAsDouble(e)))
                .sorted(Map.Entry.<NomenclatureEntry, Double>comparingByValue(Comparator.reverseOrder()))
                .toList().stream();   // дальше последовательно: forEach у параллельного потока теряет порядок
    }

    // в кандидатах эмбеддинг не нужен
    private static void add(Map<String, NomenclatureEntry> result, Map.Entry<NomenclatureEntry, Double> scored,
                            String label) {
        NomenclatureEntry e = scored.getKey();
        log.debug("  {}{} | {} | {}", label, scored.getValue(), e.code(), e.name());
        result.put(e.code(), e.withoutEmbedding());
    }

    private double bestSynonymScore(float[] query, String code) {
        double best = Double.NEGATIVE_INFINITY;
        for (float[] vector : synonymVectors.getOrDefault(code, List.of())) {
            best = Math.max(best, Vectors.cosineSimilarity(query, vector));
        }
        return best;
    }
}
