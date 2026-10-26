package com.medicaltools.common.connectors.embedding;

public interface EmbeddingConnector {
    float[] embed(String text);
}
