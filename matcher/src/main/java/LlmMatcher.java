import java.util.List;
import java.util.Optional;

import connectors.llm.ConnectorLLM;
import models.NomenclatureEntry;
import utils.*;

public record LlmMatcher(ConnectorLLM connector) implements Matcher<NomenclatureEntry> {

    @Override
    public Optional<NomenclatureEntry> findMatch(String text, List<NomenclatureEntry> nomenclature) {
        String payload = Utils.prepareBodyFromPrompt(text, nomenclature);
        var result = this.connector.sendAsync(payload).join();
        System.out.println("RAW RESPONSE: " + result);
        return Utils.parseResponse(result.toString(), nomenclature);
    }
}