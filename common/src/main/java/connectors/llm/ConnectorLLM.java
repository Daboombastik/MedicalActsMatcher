package connectors.llm;

import connectors.Connector;

import java.util.concurrent.CompletableFuture;

public interface ConnectorLLM extends Connector {
    default CompletableFuture<String> sendAsync(String payload) { return null; }
    default String sendSync(String payload) { return null; }
}