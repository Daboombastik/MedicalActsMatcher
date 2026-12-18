package com.medicaltools.parser;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.providers.Providers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class EmbedMain {
    private static final int MAX_FAILURES_IN_ROW = 5;

    public static void main(String[] args) {
        AppConfig config = AppConfig.fromEnv();
        EmbeddingConnector embedding = Providers.embedding(config);

        try (NomenclatureDbConnector db = Providers.db(config)) {
            List<NomenclatureEntry> pending = db.findWithoutEmbedding();
            System.out.println("Entries to embed: " + pending.size());

            int count = 0;
            int failuresInRow = 0;
            for (NomenclatureEntry entry : pending) {
                float[] vector;
                try {
                    vector = embedding.embed(entry.name());
                    failuresInRow = 0;
                } catch (ConnectorException e) {
                    // несколько ошибок подряд — скорее всего, сервис недоступен: нет смысла перебирать все записи
                    if (++failuresInRow >= MAX_FAILURES_IN_ROW) throw e;
                    System.err.println("Skipping: " + entry.code() + " | " + entry.name() + " (" + e.getMessage() + ")");
                    continue;
                }
                db.saveEmbedding(entry, vector);

                if (++count % 100 == 0) {
                    System.out.println("Progress: " + count + "/" + pending.size());
                }
            }
            System.out.println("Done: " + count + " embeddings saved");

            embedSynonyms(db, embedding);
        }
    }

    // векторы синонимов (CIM-10 из ClaML): по вектору на синоним, поиск берёт максимум
    private static void embedSynonyms(NomenclatureDbConnector db, EmbeddingConnector embedding) {
        List<NomenclatureEntry> pending = db.findWithoutSynonymEmbeddings();
        System.out.println("Entries with synonyms to embed: " + pending.size());

        // пятизначные коды наследуют термины родителя: больше половины синонимов повторяются
        Map<String, float[]> vectorOf = new HashMap<>();
        int count = 0;
        int failuresInRow = 0;
        for (NomenclatureEntry entry : pending) {
            List<float[]> vectors = new ArrayList<>();
            try {
                for (String synonym : entry.synonyms()) vectors.add(vectorOf.computeIfAbsent(synonym, embedding::embed));
                failuresInRow = 0;
            } catch (ConnectorException e) {
                if (++failuresInRow >= MAX_FAILURES_IN_ROW) throw e;
                System.err.println("Skipping synonyms: " + entry.code() + " (" + e.getMessage() + ")");
                continue;
            }
            db.saveSynonymEmbeddings(entry, vectors);

            if (++count % 100 == 0) {
                System.out.println("Synonyms progress: " + count + "/" + pending.size());
            }
        }
        System.out.println("Done: synonyms of " + count + " entries embedded");
    }
}

//source .env && mvn -pl parser exec:java -Dexec.mainClass="com.medicaltools.parser.EmbedMain"
