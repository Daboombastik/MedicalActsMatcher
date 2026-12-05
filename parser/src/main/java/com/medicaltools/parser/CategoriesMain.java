package com.medicaltools.parser;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.providers.Providers;

// только названия категорий CIM-10 (из ClaML) в уже собранную базу. ImportMain делает это и сам, но заодно
// перезаписывает записи и стирает их эмбеддинги — после него нужен долгий EmbedMain. Здесь эмбеддинги не трогаются
public class CategoriesMain {

    public static void main(String[] args) {
        AppConfig config = AppConfig.fromEnv();
        ClamlInclusions claml = ImportMain.loadClaml(config);
        if (claml == null) {
            System.err.println("ClaML not found: set CIM10_CLAML_PATH");
            System.exit(1);
        }
        try (NomenclatureDbConnector db = Providers.db(config)) {
            db.saveCategories(Nomenclature.CIM10, claml.categories());
        }
        System.out.println("CIM10: " + claml.categories().size() + " category names saved to " + config.dbPath());
    }
}

//source .env && mvn -pl parser exec:java -Dexec.mainClass="com.medicaltools.parser.CategoriesMain"
