package com.medicaltools.common.vector;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VectorsTest {

    @Test
    void bytesRoundTrip() {
        float[] vector = {0.5f, -1.25f, 3.0e-7f, 42f};
        assertArrayEquals(vector, Vectors.fromBytes(Vectors.toBytes(vector)));
    }

    @Test
    void fromBytesOfNullIsNull() {
        assertNull(Vectors.fromBytes(null));
    }

    @Test
    void cosineSimilarity() {
        assertEquals(1.0, Vectors.cosineSimilarity(new float[]{1, 2}, new float[]{2, 4}), 1e-9);
        assertEquals(0.0, Vectors.cosineSimilarity(new float[]{1, 0}, new float[]{0, 3}), 1e-9);
        assertThrows(IllegalArgumentException.class,
                () -> Vectors.cosineSimilarity(new float[]{1}, new float[]{1, 2}));
    }
}
