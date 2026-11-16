package com.medicaltools.web;

import com.medicaltools.common.config.AppConfig;
import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.connectors.db.NomenclatureDbConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.providers.Providers;
import com.medicaltools.matcher.CodeChoice;
import com.medicaltools.matcher.MatchingPipeline;
import com.medicaltools.matcher.Pipelines;
import com.medicaltools.matcher.TermDictionary;
import com.medicaltools.web.handlers.CorrectionLog;
import com.medicaltools.web.handlers.ErrorHandlers;
import com.medicaltools.web.handlers.Handlers;
import com.sun.net.httpserver.*;
import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;
import io.javalin.json.JavalinJackson3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        try {
            start();
        } catch (RuntimeException e) {
            // кривой конфиг или недоступная база — падаем сразу и с понятным сообщением
            log.error("Startup failed: {}", e.getMessage(), e);
            System.exit(1);
        }
    }

    private static void start() {
        // конфигурацию каждого коннектора логирует Providers при его создании
        AppConfig config = AppConfig.fromEnv();

        LlmConnector llm = Providers.llm(config);
        EmbeddingConnector embedding = Providers.embedding(config);

        // по пайплайну на каждую номенклатуру, которая есть в базе; запрос к отсутствующей — 503.
        // Эмбеддинги держим в памяти: CIM-10 на bge-m3 — около 40 тыс. × 1024 float, порядка 170 МБ
        CodeChoice choice = CodeChoice.parse(config.cim10CodeChoice());
        log.info("CIM-10 codes chosen by: {}", choice);
        TermDictionary dictionary = TermDictionary.load(config.cim10DictionaryPath());
        log.info("CIM-10 dictionary: {} rules from {}", dictionary.size(),
                config.cim10DictionaryPath().orElse("built-in dictionnaire.tsv"));
        Map<Nomenclature, MatchingPipeline> pipelines = new EnumMap<>(Nomenclature.class);
        Map<Nomenclature, Integer> entries = new EnumMap<>(Nomenclature.class);
        Map<Nomenclature, Map<String, String>> categories = new EnumMap<>(Nomenclature.class);
        try (NomenclatureDbConnector db = Providers.db(config)) {
            for (Nomenclature nomenclature : Nomenclature.values()) {
                List<NomenclatureEntry> loaded = db.findWithEmbedding(nomenclature);
                entries.put(nomenclature, loaded.size());
                if (loaded.isEmpty()) {
                    log.warn("{}: no entries with embeddings, matching disabled (run ImportMain + EmbedMain)",
                            nomenclature);
                    continue;
                }
                Map<String, List<float[]>> synonymVectors = db.findSynonymEmbeddings(nomenclature);
                log.info("{}: loaded {} entries with embeddings, {} with synonym embeddings",
                        nomenclature, loaded.size(), synonymVectors.size());
                categories.put(nomenclature, db.findCategories(nomenclature));
                log.info("{}: {} category names", nomenclature, categories.get(nomenclature).size());
                pipelines.put(nomenclature, Pipelines.llm(nomenclature, choice, llm, embedding, loaded, synonymVectors, dictionary));
            }
        }
        if (pipelines.isEmpty()) {
            throw new IllegalStateException("No nomenclature with embeddings in " + config.dbPath());
        }

        var handlers = new Handlers(pipelines, entries, categories, new CorrectionLog(Path.of(config.cim10CorrectionsPath())));

        startServer();

        Javalin.create(conf -> {
            conf.http.prefer405over404 = true;   // GET /api/match -> 405, а не 404
            // строгий Jackson: {"text": 42} — ошибка 400, а не тихое превращение числа в строку "42"
            // Jackson 3: маппер неизменяемый, настройки задаются на builder'е
            conf.jsonMapper(new JavalinJackson3().updateMapper(builder -> builder
                    .withCoercionConfig(LogicalType.Textual, coercion -> coercion
                            .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                            .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                            .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))));
            conf.requestLogger.http((ctx, ms) ->
                    log.info("{} {} -> {} in {} ms", ctx.method(), ctx.path(), ctx.status().getCode(), Math.round(ms)));
            ErrorHandlers.register(conf.routes);
            conf.routes.get("/api/health", handlers::healthCheck);
            conf.routes.post("/api/match", handlers::match);
            conf.routes.post("/api/cim10/problems", handlers::problems);
            conf.routes.post("/api/cim10/search", handlers::search);
            conf.routes.post("/api/cim10/removed", handlers::removed);
            conf.concurrency.useVirtualThreads = true;
            conf.staticFiles.add("/public", Location.CLASSPATH);
        }).start(Integer.parseInt(config.serverPort()));
    }

    private static void startServer() {
        try {
            InetSocketAddress address = new InetSocketAddress(8080);
            HttpServer server = HttpServer.create(address, 100);
            HttpHandler handler = e -> {
                try (e) {
                    if (e.getRequestURI().getPath().equals("/api/health") && e.getRequestMethod().equals("GET")) {
                        byte[] input = e.getRequestBody().readAllBytes();
                        System.out.printf("Input:%s%n%s%n",
                                new String(input, StandardCharsets.UTF_8), e.getRequestMethod());

                        byte[] body = "OK".getBytes(StandardCharsets.UTF_8);
                        e.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
                        e.sendResponseHeaders(200, body.length);
                        e.getResponseBody().write(body);
                    }
                    HttpHandlers.of(405, Headers.of("Allow", "GET"),"");
                }
            };
            server.createContext("/api/health", handler);
            server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
            server.start();
        } catch (Exception e) {
            System.out.println("Failed to start server: " + e.getMessage());
        }
    }
}
