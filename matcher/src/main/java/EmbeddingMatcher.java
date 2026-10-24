import connectors.llm.ConnectorLLM;
import connectors.llm.OllamaConnector;
import models.NomenclatureEntry;
import utils.Utils;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public record EmbeddingMatcher(ConnectorLLM connector) implements Matcher<NomenclatureEntry> {

    @Override
    public Optional<NomenclatureEntry> findMatch(String text, List<NomenclatureEntry> nomenclature) {
        return Optional.empty();
    }

    public List<NomenclatureEntry> findCandidates(
            String text,
            List<NomenclatureEntry> nomenclature,
            int topK) throws Exception {

        float[] docVector = embed(text);

        return nomenclature.stream()
                .map(e -> Map.entry(e, Utils.cosineSimilarity(docVector, e.embedding())))
                .sorted(Map.Entry.<NomenclatureEntry, Double>comparingByValue().reversed())
                .limit(topK)
                .peek(e -> System.out.printf("  %.3f | %s | %s%n",
                        e.getValue(), e.getKey().code(), e.getKey().name()))
                .map(e -> new NomenclatureEntry(e.getKey().code(), e.getKey().name(), null))
                .toList();
    }

    private float[] embed(String text) throws Exception {
        String body = "{\"model\":\"nomic-embed-text\",\"input\":"
                + Utils.jsonEscape(text) + "}";

        HttpRequest request = HttpRequest.newBuilder()
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .uri(URI.create("http://localhost:11434/api/embed"))
                .header("Content-Type", "application/json")
                .build();

        CompletableFuture<String> response = ((OllamaConnector)this.connector).sendAsync(request, HttpResponse.BodyHandlers.ofString());
        return Utils.parseEmbedding(response.join());
    }
}
