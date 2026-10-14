import java.net.http.HttpClient;
import java.util.List;
import java.util.Optional;

import connectors.llm.ConnectorLLM;
import models.NomenclatureEntry;
import utils.*;

public class LlmMatcher implements Matcher<NomenclatureEntry> {

    private final ConnectorLLM<HttpClient> connector;

    public LlmMatcher(ConnectorLLM connector){
        this.connector = connector;
    }

    @Override
    public Optional<NomenclatureEntry> findMatch(String text, List<NomenclatureEntry> nomenclature) {
        String payload = Utils.prepareBodyFromPrompt(text, nomenclature);
        String result = this.connector.sendAsync(payload).join();
        System.out.println("RAW RESPONSE: " + result);
        return Utils.parseResponse(result, nomenclature);
    }
}