package connectors.llm;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

public class OllamaConnector implements ConnectorLLM<HttpClient, String> {

    private final URI uri;
    private final HttpClient httpClient;
    private final Function<Throwable, String> errMsg;

    public OllamaConnector() {
        String envUri = System.getenv("OLLAMA_URI");
        this.uri = URI.create(envUri != null ? envUri : "http://localhost:11434/api/chat");
        this.httpClient = HttpClient.newHttpClient();
        this.errMsg = (err) -> "Ollama request failed: " + err.getMessage();
    }

    public HttpClient connect() {
        return this.httpClient;
    }

    public void close() {}

    public CompletableFuture<String> sendAsync(String payload) {
        HttpRequest.BodyPublisher bodyPublisher = HttpRequest.BodyPublishers.ofString(payload);
        HttpResponse.BodyHandler<String> bodyHandler = HttpResponse.BodyHandlers.ofString();
        HttpRequest httpRequest = HttpRequest.newBuilder()
                .POST(bodyPublisher)
                .uri(this.uri)
                .header("Content-Type", "application/json")
                .build();

        return this.httpClient
                .sendAsync(httpRequest, bodyHandler)
                .thenApply(HttpResponse::body);
    }

    public CompletableFuture<String> sendAsync(HttpRequest request, HttpResponse.BodyHandler<String> handler ) {
        return this.httpClient
                .sendAsync(request, handler)
                .thenApply(HttpResponse::body);
    }

    @Override
    public String sendSync(String payload) {
        HttpRequest.BodyPublisher bodyPublisher = HttpRequest.BodyPublishers.ofString(payload);
        HttpResponse.BodyHandler<String> bodyHandler = HttpResponse.BodyHandlers.ofString();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .POST(bodyPublisher)
                    .uri(uri)
                    .header("Content-Type", "application/json")
                    .build();
            return httpClient
                    .send(request, bodyHandler)
                    .body();
        } catch (Exception err) {
            throw new RuntimeException(errMsg.apply(err), err);
        }
    }
}