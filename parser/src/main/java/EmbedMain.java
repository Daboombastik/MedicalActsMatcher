import connectors.db.SqliteConnector;
import models.NomenclatureEntry;
import utils.Utils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.util.List;

public class EmbedMain {
    public static void main(String[] args) throws Exception {
        String dbPath = Utils.requireEnv("DB_FILE_PATH");
        String ollamaUri = System.getenv("OLLAMA_URI") != null
                ? System.getenv("OLLAMA_URI")
                : "http://localhost:11434";
        SqliteConnector connector = new SqliteConnector(dbPath);

        try (var conn = connector.connect()) {
            List<NomenclatureEntry> pending = connector.loadWithoutEmbedding();
            System.out.println("Entries to embed: " + pending.size());

            HttpClient http = HttpClient.newHttpClient();
            int count = 0;
            for (NomenclatureEntry entry : pending) {
                var name = Utils.jsonEscape(entry.name());
                String body = """
                    {"model":"nomic-embed-text","input":%s}
                    """.formatted(name);

                HttpRequest request = HttpRequest.newBuilder()
                        .POST(HttpRequest.BodyPublishers.ofString(body))
                        .uri(URI.create(ollamaUri + "/api/embed"))
                        .header("Content-Type", "application/json")
                        .build();

                String response = http.send(request, HttpResponse.BodyHandlers.ofString()).body();
                float[] vector = parseEmbedding(response);
                if (vector == null) {
                    System.err.println("Skipping: " + entry.code() + " | " + entry.name());
                    continue;
                }
                connector.saveEmbedding(entry.code(), vector);

                if (++count % 100 == 0) {
                    System.out.println("Progress: " + count + "/" + pending.size());
                }
            }
            System.out.println("Done: " + count + " embeddings saved");
        }
    }

    private static float[] parseEmbedding(String json) {
        // ищем "embeddings":[[...]]
        int start = json.indexOf("[[");
        int end = json.indexOf("]]");

        if (start == -1 || end == -1 || end < start) {
            System.err.println("Unexpected response format: " +
                    json.substring(0, Math.min(json.length(), 200)));
            return null;  // вернём null — обработаем ниже
        }

        String[] parts = json.substring(start + 2, end).split(",");
        float[] vector = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            vector[i] = Float.parseFloat(parts[i].trim());
        }
        return vector;
    }
}