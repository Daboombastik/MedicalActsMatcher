import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublisher;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandler;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import models.NomenclatureEntry;
import utils.*;

public class LlmMatcher implements Matcher<NomenclatureEntry> {

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final URI uri = URI.create("http://localhost:11434/api/chat");
    private final BiFunction<HttpResponse<String>, Throwable, HttpResponse<String>> fn = (res, err) -> {
        if (err != null) throw new RuntimeException(err);
        return res;
    };

    @Override
    public Optional<NomenclatureEntry> findMatch(String text, List<NomenclatureEntry> nomenclature) {
        String body = Utils.prepareBodyFromPrompt(text, nomenclature);
        BodyPublisher bodyPublisher = BodyPublishers.ofString(body);
        BodyHandler<String> bodyHandler = BodyHandlers.ofString();
        HttpRequest httpRequest = HttpRequest.newBuilder()
            .POST(bodyPublisher)
            .uri(uri)
            .header("Content-Type", "application/json")
            .build();

        CompletableFuture<HttpResponse<String>> responseAsync = this.httpClient
            .sendAsync(httpRequest, bodyHandler)
            .handleAsync(fn);

        String res = responseAsync.join().body();
        System.out.println("RAW RESPONSE: " + res);  // временно
        return Utils.parseResponse(res, nomenclature);
    }
}
