import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

import connectors.db.ConnectorDB;
import connectors.db.SqliteConnector;
import connectors.llm.ConnectorLLM;
import connectors.llm.OllamaConnector;
import models.*;
import utils.Utils;

public class Main {

    public static void main(String[] args) throws IOException {
        String docPath = Utils.requireEnv("ACTS_FILE_PATH");
        String dbPath = Utils.requireEnv("DB_FILE_PATH");

//        Path docFile = Path.of(docPath);
//        String text = DocxParser.extractEvolutionSection(docFile)
//                .orElseThrow(() -> new RuntimeException("Section EVOLUTION not found in: " + docPath));

        List<NomenclatureEntry> nomenclature;
        List<NomenclatureEntry> candidates;
        Matcher<NomenclatureEntry> matcher;
        Optional<NomenclatureEntry> result;

        ConnectorDB<Connection, NomenclatureEntry> connectorDB = new SqliteConnector(dbPath);
        ConnectorLLM<HttpClient, String> connectorLLM = new OllamaConnector();
        matcher = new EmbeddingMatcher(connectorLLM);

        try (Connection connection = connectorDB.connect()) {
            nomenclature = ((SqliteConnector) connectorDB).loadAllWithEmbedding();
            candidates = ((EmbeddingMatcher) matcher).findCandidates(text, nomenclature, 15);
        } catch (Exception e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }

//        List<NomenclatureEntry> candidates = matcher.score(text, nomenclature);
//        System.out.println("Candidates (" + candidates.size() + "):");
//        candidates.forEach(e -> System.out.println("  " + e.code() + " | " + e.name()));

        matcher = new LlmMatcher(connectorLLM);
        result = matcher.findMatch(text, candidates);
        print(result.orElse(new NomenclatureEntry(null, null, null)));
    }

    private static void print(NomenclatureEntry entry) {
        System.out.println("Entry: " + entry);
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
//mvn -pl parser exec:java -Dexec.mainClass="ActParser" -Dexec.args="./ressources/acts/CCAM_V84_VF.xls"
//source .env && mvn -pl matcher exec:java -Dexec.mainClass="Main"