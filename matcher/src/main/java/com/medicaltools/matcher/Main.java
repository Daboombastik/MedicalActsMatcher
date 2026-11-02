package com.medicaltools.matcher;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.providers.Providers;

import java.util.List;
import java.util.Optional;

public class Main {

    private static final int TOP_K = 15;

    public static void main(String[] args) {
        AppConfig config = AppConfig.fromEnv();

//        Path docFile = Path.of(AppConfig.requireEnv("ACTS_FILE_PATH"));
//        String text = DocxSectionExtractor.extractEvolutionSection(docFile)
//                .orElseThrow(() -> new RuntimeException("Section EVOLUTION not found in: " + docFile));

        List<NomenclatureEntry> nomenclature;
        try (NomenclatureDbConnector db = Providers.db(config)) {
            nomenclature = db.findWithEmbedding();
        }

        MatchingPipeline pipeline = new MatchingPipeline(
                new EmbeddingRetriever(Providers.embedding(config), nomenclature),
                new LlmMatcher(Providers.llm(config)),
                TOP_K);
//        альтернатива без LLM/эмбеддингов:
//        new MatchingPipeline(new TokenOverlapRetriever(nomenclature), new TokenOverlapMatcher(), TOP_K);

        Optional<NomenclatureEntry> result = pipeline.match(text);
        System.out.println("Entry: " + result.map(NomenclatureEntry::toString).orElse("not found"));
    }

    private static final String text = """
            EVOLUTION DANS LE SERVICE
            Tentative de désobstruction d'une occlusion chronique de la coronaire droite. Patient stable, absence de douleur thoracique. Angioplastie de la coronaire droite : double abord artériel radial droit et gauche. Franchissement de l'occlusion chronique de la coronaire droite moyenne au guide, selon la technique du parallel wire. Application d'un ballon actif puis implantation d'un stent actif au niveau de la coronaire droite moyenne avec un bon résultat sans complication. Fermeture des abords artériels par pansement compressif.
            CONCLUSION
            Succès de désobstruction de la coronaire droite moyenne avec pose d'un stent actif nécessitant un traitement par bithérapie antiagrégant plaquettaire pendant 6 mois.
            TRAITEMENTS DE SORTIE
            ASPIRINE 75 MG : 1 CP LE MATIN
            CLOPIDOGREL 75 MG : 1 CP LE MATIN
            """;
}
//source .env && mvn -pl matcher exec:java -Dexec.mainClass="com.medicaltools.matcher.Main"
