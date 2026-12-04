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
import java.util.Map;
import java.util.Locale;

public class Main {

    public static void main(String[] args) throws IOException {
        AppConfig config = AppConfig.fromEnv();
        // номенклатура — первый аргумент (CCAM по умолчанию): -Dexec.args=CIM10
        Nomenclature target = args.length > 0 ? Nomenclature.valueOf(args[0].toUpperCase(Locale.ROOT)) : Nomenclature.CCAM;

        Path docFile = Path.of(config.docPath());
        String text = Files.readString(docFile);

        List<NomenclatureEntry> nomenclature;
        Map<String, List<float[]>> synonymVectors;
        try (NomenclatureDbConnector db = Providers.db(config)) {
            nomenclature = db.findWithEmbedding(target);
            synonymVectors = db.findSynonymEmbeddings(target);
        }

        MatchingPipeline pipeline = Pipelines.llm(
                target, Providers.llm(config), Providers.embedding(config), nomenclature, synonymVectors);
//        альтернатива без LLM/эмбеддингов:
//        new SinglePassPipeline(new TokenOverlapRetriever(nomenclature), new TokenOverlapMatcher(), target.topK());

        List<NomenclatureEntry> result = pipeline.match(text);
        if (result.isEmpty()) System.out.println("Entry: not found");
        result.forEach(e -> System.out.println("Entry: " + e));
    }
}
//source .env && mvn -pl matcher exec:java -Dexec.mainClass="com.medicaltools.matcher.Main" [-Dexec.args=CIM10]
