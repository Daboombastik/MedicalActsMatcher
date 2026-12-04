package com.medicaltools.common.vector;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class Vectors {

    private Vectors() {}

    public static byte[] toBytes(float[] vector) {
        ByteBuffer buf = ByteBuffer.allocate(vector.length * Float.BYTES)
                .order(ByteOrder.LITTLE_ENDIAN);
        for (float v : vector) buf.putFloat(v);
        return buf.array();
    }

    // null в БД (эмбеддинг ещё не посчитан) → null
    public static float[] fromBytes(byte[] bytes) {
        if (bytes == null) return null;
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        float[] vector = new float[bytes.length / Float.BYTES];
        for (int i = 0; i < vector.length; i++) vector[i] = buf.getFloat();
        return vector;
    }

    public static double cosineSimilarity(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalArgumentException(
                    "Vector dimensions differ: " + a.length + " vs " + b.length);
        }
        double dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot   += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    // несколько векторов одной размерности подряд в одном BLOB (векторы синонимов записи)
    public static byte[] concatToBytes(java.util.List<float[]> vectors) {
        ByteBuffer buf = ByteBuffer.allocate(vectors.stream().mapToInt(v -> v.length).sum() * Float.BYTES)
                .order(ByteOrder.LITTLE_ENDIAN);
        for (float[] vector : vectors) for (float v : vector) buf.putFloat(v);
        return buf.array();
    }

    // обратно: count векторов равной длины; null → пустой список
    public static java.util.List<float[]> splitFromBytes(byte[] bytes, int count) {
        if (bytes == null || count == 0) return java.util.List.of();
        float[] all = fromBytes(bytes);
        if (all.length % count != 0) {
            throw new IllegalArgumentException(all.length + " floats cannot be split into " + count + " vectors");
        }
        int dim = all.length / count;
        java.util.List<float[]> vectors = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) vectors.add(java.util.Arrays.copyOfRange(all, i * dim, (i + 1) * dim));
        return java.util.List.copyOf(vectors);
    }
}
