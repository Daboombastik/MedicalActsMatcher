package com.medicaltools.parser;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.providers.Providers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

// импортирует в DB все номенклатуры, для которых есть файл; эмбеддинги потом считает EmbedMain
public class ImportMain {

    static Parser<NomenclatureEntry> parserFor(Nomenclature nomenclature, ClamlInclusions claml) {
        return switch (nomenclature) {
            case CCAM -> new CcamParser();
            case CIM10 -> new Cim10Parser(claml);
        };
    }

    // синонимы и названия категорий CIM-10 из ClaML; нет файла — null, импортируем без них, но громко
    static ClamlInclusions loadClaml(AppConfig config) {
        Optional<String> path = config.cim10ClamlPath();
        if (path.isEmpty() || !Files.isRegularFile(Path.of(path.get()))) {
            System.out.println("CIM10: WARNING ClaML not found (" + path.orElse("CIM10_CLAML_PATH not set")
                    + "), importing without synonyms");
            return null;
        }
        ClamlInclusions inclusions = ClamlInclusions.load(Path.of(path.get()));
        System.out.println("CIM10: " + inclusions.size() + " ClaML classes from " + path.get());
        return inclusions;
    }

    public static void main(String[] args) {
        AppConfig config = AppConfig.fromEnv();

        try (NomenclatureDbConnector db = Providers.db(config)) {
            db.initSchema();
            for (Nomenclature nomenclature : Nomenclature.values()) {
                Optional<String> path = config.nomenclaturePath(nomenclature);
                if (path.isEmpty()) {
                    System.out.println(nomenclature + ": file not configured, skipped");
                    continue;
                }
                // файл CIM-10 не в git: на свежем клоне его может не быть — CCAM всё равно импортируем
                if (!Files.isRegularFile(Path.of(path.get()))) {
                    System.out.println(nomenclature + ": WARNING file not found, skipped: " + path.get());
                    continue;
                }
                ClamlInclusions claml = nomenclature == Nomenclature.CIM10 ? loadClaml(config) : null;
                List<NomenclatureEntry> entries = parserFor(nomenclature, claml).parse(path.get());
                db.replaceAll(nomenclature, entries);
                if (claml != null) {
                    db.saveCategories(nomenclature, claml.categories());
                    System.out.println(nomenclature + ": " + claml.categories().size() + " category names");
                }
                long withSynonyms = entries.stream().filter(e -> !e.synonyms().isEmpty()).count();
                System.out.println(nomenclature + ": " + entries.size() + " entries (" + withSynonyms
                        + " with synonyms) from " + path.get());
            }
            System.out.println("Saved to: " + config.dbPath());
        }
    }
}

//source .env && mvn -pl parser exec:java -Dexec.mainClass="com.medicaltools.parser.ImportMain"
