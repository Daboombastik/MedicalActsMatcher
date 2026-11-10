package com.medicaltools.parser;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.providers.Providers;

import java.util.List;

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
                db.saveEmbedding(entry.code(), vector);

                if (++count % 100 == 0) {
                    System.out.println("Progress: " + count + "/" + pending.size());
                }
            }
            System.out.println("Done: " + count + " embeddings saved");
        }
    }
}

//source .env && mvn -pl parser exec:java -Dexec.mainClass="com.medicaltools.parser.EmbedMain"
