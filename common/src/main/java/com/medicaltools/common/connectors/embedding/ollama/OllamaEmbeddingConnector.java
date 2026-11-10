package com.medicaltools.common.connectors.embedding.ollama;

import tools.jackson.databind.JsonNode;
import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.ConnectorFailure;
import com.medicaltools.common.connectors.embedding.EmbeddingConnector;
import com.medicaltools.common.connectors.ollama.OllamaClient;

public final class OllamaEmbeddingConnector implements EmbeddingConnector {

    record EmbedRequest(String model, String input) {}

    private final OllamaClient client;
    private final String model;

    public OllamaEmbeddingConnector(OllamaClient client, String model) {
        this.client = client;
        this.model = model;
    }

    @Override
    public float[] embed(String text) {
        return extractEmbedding(client.post("/api/embed", new EmbedRequest(model, text)));
    }

    // {"model":"...","embeddings":[[0.1, -0.2, ...]], ...}
    static float[] extractEmbedding(JsonNode response) {
        JsonNode values = response.path("embeddings").path(0);
        if (!values.isArray() || values.isEmpty()) {
            throw new ConnectorException(ConnectorFailure.INVALID_RESPONSE,
                    "Unexpected Ollama embed response: " + response);
        }
        float[] vector = new float[values.size()];
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) values.get(i).asDouble();
        }
        return vector;
    }
}
