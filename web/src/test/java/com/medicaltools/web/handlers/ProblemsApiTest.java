package com.medicaltools.web.handlers;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.matcher.ItemExtractor;
import com.medicaltools.matcher.SuggestingPipeline;
import com.medicaltools.matcher.TermDictionary;
import io.javalin.Javalin;
import io.javalin.json.JavalinJackson3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// проверки запросов CIM-10 через настоящий HTTP; LLM и поиск — заглушки
class ProblemsApiTest {

    @TempDir
    Path dir;
    private Path journal;
    private Javalin app;

    @BeforeEach
    void start() {
        journal = dir.resolve("corrections.tsv");
        var pipeline = new SuggestingPipeline(new ItemExtractor(prompt -> LlmConnector.Answer.of("Chute"), "%s"),
                (text, topK) -> text.equals("Inconnu") ? List.of()
                        : List.of(new NomenclatureEntry(Nomenclature.CIM10, "R51", "Céphalée", null)), 5, TermDictionary.empty());
        var handlers = new Handlers(Map.of(Nomenclature.CIM10, pipeline), Map.of(Nomenclature.CIM10, 1), Map.of(),
                new CorrectionLog(journal));
        app = Javalin.create(conf -> {
            conf.jsonMapper(new JavalinJackson3());
            ErrorHandlers.register(conf.routes);
            conf.routes.post("/problems", handlers::problems);
            conf.routes.post("/search", handlers::search);
            conf.routes.post("/removed", handlers::removed);
        }).start("127.0.0.1", 0);
    }

    @AfterEach
    void stop() {
        app.stop();
    }

    private int post(String path, String json) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + app.port() + path))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json)).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    private static String problems(int count, int length) {
        return "{\"problems\":[" + String.join(",", Collections.nCopies(count, "\"" + "x".repeat(length) + "\"")) + "]}";
    }

    @Test
    void searchLimits() throws Exception {
        assertEquals(200, post("/search", problems(Handlers.MAX_PROBLEMS, Handlers.MAX_PROBLEM_LENGTH)));
        assertEquals(400, post("/search", problems(Handlers.MAX_PROBLEMS + 1, 1)));
        assertEquals(400, post("/search", problems(1, Handlers.MAX_PROBLEM_LENGTH + 1)));
        assertEquals(400, post("/search", "{\"problems\":[\" \", null]}"));
        assertEquals(404, post("/search", "{\"problems\":[\"Inconnu\"]}"));
    }

    @Test
    void textLimit() throws Exception {
        assertEquals(200, post("/problems", "{\"text\":\"" + "x".repeat(Handlers.MAX_TEXT_LENGTH) + "\"}"));
        assertEquals(413, post("/problems", "{\"text\":\"" + "x".repeat(Handlers.MAX_TEXT_LENGTH + 1) + "\"}"));
    }

    @Test
    void removedProblemGoesToTheJournal() throws Exception {
        assertEquals(204, post("/removed", "{\"proposed\":[\"Chute\"]}"));
        assertTrue(Files.readString(journal).endsWith("\tChute\t\n"));
        assertEquals(400, post("/removed", "{\"proposed\":[]}"));
    }
}
