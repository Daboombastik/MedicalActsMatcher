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

    @Test
    void addsBestBySynonymThatNameRankingMissed() {
        // запрос (1, 0): по названию лидируют A и B; у C название далеко, но синоним точно совпадает;
        // у D синоним похуже, у A синоним тоже есть, но A уже в списке
        List<NomenclatureEntry> nomenclature = List.of(
                new NomenclatureEntry(Nomenclature.CIM10, "A01", "a", new float[]{1, 0.1f}),
                new NomenclatureEntry(Nomenclature.CIM10, "B01", "b", new float[]{1, 0.2f}),
                new NomenclatureEntry(Nomenclature.CIM10, "C01", "c", new float[]{0, 1}),
                new NomenclatureEntry(Nomenclature.CIM10, "D01", "d", new float[]{0, 1}),
                new NomenclatureEntry(Nomenclature.CIM10, "E01", "e", new float[]{0, 1}));
        var synonyms = java.util.Map.of(
                "A01", List.of(new float[]{1, 0}),
                "C01", List.of(new float[]{0, 1}, new float[]{1, 0}),
                "D01", List.of(new float[]{1, 0.5f}));

        var codes = new EmbeddingRetriever(new FakeEmbeddingConnector(1, 0), nomenclature, synonyms, 1)
                .retrieve("texte", 2).stream().map(NomenclatureEntry::code).toList();

        assertEquals(List.of("A01", "B01", "C01"), codes, "max over synonym vectors; already listed codes skipped");
    }

    @Test
    void bestOfRanksByBestOfNameAndSynonyms() {
        // запрос (1, 0): у C название далеко, но синоним совпадает точно — C первым; B без синонимов — по названию
        List<NomenclatureEntry> nomenclature = List.of(
                new NomenclatureEntry(Nomenclature.CIM10, "A01", "a", new float[]{1, 1}),
                new NomenclatureEntry(Nomenclature.CIM10, "B01", "b", new float[]{1, 0.2f}),
                new NomenclatureEntry(Nomenclature.CIM10, "C01", "c", new float[]{0, 1}));
        var synonyms = java.util.Map.of("C01", List.of(new float[]{0, 1}, new float[]{1, 0}));

        var codes = EmbeddingRetriever.bestOf(new FakeEmbeddingConnector(1, 0), nomenclature, synonyms)
                .retrieve("texte", 2).stream().map(NomenclatureEntry::code).toList();

        assertEquals(List.of("C01", "B01"), codes, "exactly topK, one ranking");
    }
}
