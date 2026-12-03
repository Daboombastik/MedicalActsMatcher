package com.medicaltools.matcher;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EmbeddingRetrieverTest {

    @Test
    void returnsTopKByCosineWithoutEmbeddings() {
        List<NomenclatureEntry> nomenclature = List.of(
                new NomenclatureEntry(Nomenclature.CCAM, "FAR0001", "loin", new float[]{0, 1}),
                new NomenclatureEntry(Nomenclature.CCAM, "NEAR001", "proche", new float[]{1, 0.1f}),
                new NomenclatureEntry(Nomenclature.CCAM, "MID0001", "moyen", new float[]{1, 1}),
                new NomenclatureEntry(Nomenclature.CCAM, "NONE001", "sans embedding", null));

        var retriever = new EmbeddingRetriever(new FakeEmbeddingConnector(1, 0), nomenclature);
        List<NomenclatureEntry> top = retriever.retrieve("texte", 2);

        assertEquals(List.of("NEAR001", "MID0001"), top.stream().map(NomenclatureEntry::code).toList());
        assertTrue(top.stream().allMatch(e -> e.embedding() == null));
    }
}
