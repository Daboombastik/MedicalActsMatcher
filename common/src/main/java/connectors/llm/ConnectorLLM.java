package connectors.llm;

import connectors.Connector;
import models.NomenclatureEntry;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface ConnectorLLM<T, R> extends Connector<T> {
    CompletableFuture<R> sendAsync(R payload);

    default R sendSync(R payload) {
        return null;
    }

    default List<NomenclatureEntry> findCandidates(String text, List<NomenclatureEntry> nomenclature, int limit) {
        return Collections.emptyList();
    }
}