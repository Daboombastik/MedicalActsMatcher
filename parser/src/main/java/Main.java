import connectors.db.ConnectorDB;
import models.*;
import connectors.db.SqliteConnector;
import java.util.*;
import java.sql.*;
import utils.Utils;


public class Main {
    public static void main(String[] args) {
        String docPath = Utils.requireEnv("ACTS_FILE_PATH");
        String dbPath  = Utils.requireEnv("DB_FILE_PATH");

        Parser<NomenclatureEntry> parser = new XmlParser();
        List<NomenclatureEntry> acts = parser.parse(docPath);
        System.out.println("Parsed: " + acts.size() + " entries");

        ConnectorDB connector = new SqliteConnector(dbPath);
        try (Connection conn = (Connection)connector.connect()) {
            connector.initSchema();
            connector.saveAll(acts);
            System.out.println("Saved to: " + dbPath);
        } catch (Exception e) {
            throw new RuntimeException("Database error: " + e.getMessage(), e);
        }
    }
}

//mvn -pl parser exec:java -Dexec.mainClass="ActParser" -Dexec.args="./ressources/acts/CCAM_V84_VF.xls"
//source .env && mvn -pl parser exec:java -Dexec.mainClass="Main"