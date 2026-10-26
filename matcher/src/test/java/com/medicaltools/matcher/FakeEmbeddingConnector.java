package com.medicaltools.matcher;

import com.medicaltools.common.connectors.embedding.EmbeddingConnector;

// всегда возвращает один и тот же вектор
class FakeEmbeddingConnector implements EmbeddingConnector {

    private final float[] vector;

    FakeEmbeddingConnector(float... vector) {
        this.vector = vector;
    }

    @Override
    public float[] embed(String text) {
        return vector;
    }
}
