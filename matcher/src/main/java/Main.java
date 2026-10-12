import connectors.db.Connector;
import connectors.db.SqliteConnector;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import models.*;
import utils.Utils;
import prompts.*;

public class Main {

    public static void main(String[] args) {
        String docPath = Utils.requireEnv("ACTS_FILE_PATH");
        String dbPath = Utils.requireEnv("DB_FILE_PATH");

        Connector connector = new SqliteConnector();
        List<NomenclatureEntry> nomenclature;
        Matcher<NomenclatureEntry> matcher;
        Optional<NomenclatureEntry> result;
        try (Connection connection = connector.connect(dbPath)) {
            nomenclature = connector.loadAll(connection);
        } catch (SQLException e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }

        matcher = new TokenOverlapMatcher();
        List<NomenclatureEntry> candidates = matcher.score(text, nomenclature);
        System.out.println("Candidates (" + candidates.size() + "):");
        candidates.forEach(e -> System.out.println("  " + e.code() + " | " + e.name()));
        matcher = new LlmMatcher();
        result = matcher.findMatch(text, candidates);
        print(result);
    }

    private static void print(Optional<NomenclatureEntry> entry) {
        entry.ifPresentOrElse(
            e -> System.out.println("Found: " + e),
            () -> System.out.println("Not found")
        );
    }

    private static String text = """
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
