package com.medicaltools.parser;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.providers.Providers;

import java.util.List;

public class ImportMain {
    public static void main(String[] args) {
        String docPath = AppConfig.requireEnv("ACTS_FILE_PATH");
        AppConfig config = AppConfig.fromEnv();

        Parser<NomenclatureEntry> parser = new XlsNomenclatureParser();
        List<NomenclatureEntry> acts = parser.parse(docPath);
        System.out.println("Parsed: " + acts.size() + " entries");

        try (NomenclatureDbConnector db = Providers.db(config)) {
            db.initSchema();
            db.saveAll(acts);
            System.out.println("Saved to: " + config.dbPath());
        }
    }
}

//source .env && mvn -pl parser exec:java -Dexec.mainClass="com.medicaltools.parser.ImportMain"
