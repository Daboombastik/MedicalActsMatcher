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
        // CLI для отладки: показываем выписанное и кандидатов. До создания первого логгера
        System.setProperty("org.slf4j.simpleLogger.log.com.medicaltools.matcher", "debug");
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
                target, CodeChoice.parse(config.cim10CodeChoice()), Providers.llm(config), Providers.embedding(config),
                nomenclature, synonymVectors, TermDictionary.load(config.cim10DictionaryPath()));
//        альтернатива без LLM/эмбеддингов:
//        new SinglePassPipeline(new TokenOverlapRetriever(nomenclature), new TokenOverlapMatcher(), target.topK());

        List<Finding> findings = pipeline.match(text);
        if (findings.isEmpty()) System.out.println("Not found");
        for (Finding finding : findings) {
            System.out.println(finding.problem() == null ? "Codes:" : finding.problem());
            finding.codes().forEach(e -> System.out.println("  " + target.display(e.code()) + "  " + e.name()));
        }
    }
}
//source .env && mvn -pl matcher exec:java -Dexec.mainClass="com.medicaltools.matcher.Main" [-Dexec.args=CIM10]
