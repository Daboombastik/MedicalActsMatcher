package com.medicaltools.matcher;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.providers.Providers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class Main {

    private static final int TOP_K = 15;

    public static void main(String[] args) throws IOException {
        AppConfig config = AppConfig.fromEnv();

        Path docFile = Path.of(config.docPath());
        String text = Files.readString(docFile);

        List<NomenclatureEntry> nomenclature;
        try (NomenclatureDbConnector db = Providers.db(config)) {
            nomenclature = db.findWithEmbedding(Nomenclature.CCAM);
        }

        MatchingPipeline pipeline = new MatchingPipeline(
                new EmbeddingRetriever(Providers.embedding(config), nomenclature),
                new LlmMatcher(Providers.llm(config), Nomenclature.CCAM),
                TOP_K);
//        альтернатива без LLM/эмбеддингов:
//        new MatchingPipeline(new TokenOverlapRetriever(nomenclature), new TokenOverlapMatcher(), TOP_K);

        List<NomenclatureEntry> result = pipeline.match(text);
        if (result.isEmpty()) System.out.println("Entry: not found");
        result.forEach(e -> System.out.println("Entry: " + e));
    }
}
//source .env && mvn -pl matcher exec:java -Dexec.mainClass="com.medicaltools.matcher.Main"
