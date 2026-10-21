package connectors.llm;

import connectors.Connector;

import java.util.concurrent.CompletableFuture;

public interface ConnectorLLM<T, R> extends Connector<T> {
    default CompletableFuture<R> sendAsync(R payload) {
        return null;
    }

    default CompletableFuture<R> sendAsync(Object...args) {
        return null;
    }

    default R sendSync(R payload) {
        return null;
    }
}