package com.medicaltools.common.connectors.embedding.ollama;

import tools.jackson.databind.ObjectMapper;
import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.ConnectorFailure;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OllamaEmbeddingConnectorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void extractsFirstEmbedding() throws Exception {
        String json = """
                {"model":"nomic-embed-text","embeddings":[[0.25,-1.5,3e-2]],"total_duration":1}""";
        assertArrayEquals(new float[]{0.25f, -1.5f, 0.03f},
                OllamaEmbeddingConnector.extractEmbedding(mapper.readTree(json)));
    }

    @Test
    void rejectsMissingEmbeddings() throws Exception {
        ConnectorException e = assertThrows(ConnectorException.class,
                () -> OllamaEmbeddingConnector.extractEmbedding(mapper.readTree("{\"embeddings\":[]}")));
        assertEquals(ConnectorFailure.INVALID_RESPONSE, e.failure());
    }
}
