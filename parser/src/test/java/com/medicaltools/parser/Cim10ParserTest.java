package com.medicaltools.parser;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class Cim10ParserTest {

    // строки в формате LIBCIM10MULTI.TXT; файл пишем как в оригинале: ISO-8859-1 + CRLF
    private static final String FIXTURE = String.join("\r\n",
            "I25   |3|NNN|3|CARDIOPATHIE ISCHEM. CHRON.|Cardiopathie ischémique chronique",
            "I251  |0|OOO|0|CARDIOPATHIE ARTERIOSCLEREUSE|Cardiopathie artérioscléreuse",
            "E1100 |0|OOO|0|DIABETE TYPE 2 INSULINOTRAITE, AVEC COMA|Diabète sucré de type 2, insulinotraité, avec coma",
            "C169+0|0|OOO|0|T.M. ESTOMAC FAM. GENE CDH1|Tumeur maligne de l'estomac, familiale liée au gène CDH 1",
            "V010  |2|NNO|1|PIET. BLES. DS COLL. AV. CYCL., AHC|",
            "",
            "ligne cassée",
            "XXXX  |0|OOO|0|PAS UN CODE|Pas un code") + "\r\n";

    private static List<NomenclatureEntry> parse(Path dir) throws IOException {
        Path file = dir.resolve("LIBCIM10MULTI.TXT");
        Files.writeString(file, FIXTURE, StandardCharsets.ISO_8859_1);
        return new Cim10Parser().parse(file.toString());
    }

    @Test
    void parsesCodesAndFullLabels(@TempDir Path dir) throws IOException {
        List<NomenclatureEntry> entries = parse(dir);

        assertEquals(List.of("I251", "E1100", "C169+0", "V010"),
                entries.stream().map(NomenclatureEntry::code).toList());
        assertTrue(entries.stream().allMatch(e -> e.nomenclature() == Nomenclature.CIM10 && e.embedding() == null));
        assertEquals("Cardiopathie artérioscléreuse", entries.get(0).name(), "ISO-8859-1 accents decoded");
    }

    @Test
    void skipsParentCategories(@TempDir Path dir) throws IOException {
        assertTrue(parse(dir).stream().noneMatch(e -> e.code().equals("I25")));
    }

    @Test
    void fallsBackToShortLabelWhenFullIsEmpty(@TempDir Path dir) throws IOException {
        NomenclatureEntry v010 = parse(dir).stream().filter(e -> e.code().equals("V010")).findFirst().orElseThrow();
        assertEquals("PIET. BLES. DS COLL. AV. CYCL., AHC", v010.name());
    }

    @Test
    void missingFileFails(@TempDir Path dir) {
        assertThrows(UncheckedIOException.class,
                () -> new Cim10Parser().parse(dir.resolve("absent.txt").toString()));
    }
}
