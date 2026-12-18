package com.medicaltools.parser;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClamlInclusionsTest {

    // фрагмент в формате ClaML ANS; DOCTYPE ссылается на внешний DTD, которого нет, — парсер не должен его грузить
    private static final String CLAML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE ClaML SYSTEM "ClaML.dtd">
            <ClaML version="2.0.0">
              <Class code="I10-I15" kind="block">
                <Rubric kind="inclusion"><Label>terme du bloc, ne pas prendre</Label></Rubric>
              </Class>
              <Class code="I10" kind="category">
                <Rubric kind="preferred"><Label>Hypertension essentielle (primitive)</Label></Rubric>
                <Rubric kind="inclusion"><Label>Hypertension (artérielle)   (bénigne)</Label></Rubric>
                <Rubric kind="inclusion"><Label>Tension artérielle élevée</Label></Rubric>
                <Rubric kind="exclusion"><Label>avec atteinte cérébrovasculaire<Reference>I60-I69</Reference></Label></Rubric>
              </Class>
              <Class code="I25" kind="category">
                <Rubric kind="preferred"><Label>Cardiopathie ischémique chronique<Reference>I20-I25</Reference></Label></Rubric>
                <Rubric kind="inclusion"><Label>terme général de la catégorie</Label></Rubric>
              </Class>
              <Class code="I25.1" kind="category">
                <Rubric kind="inclusion">
                  <Label><Fragment type="item">Athérome</Fragment><Fragment type="item">des (artères) coronaires</Fragment></Label>
                </Rubric>
                <Rubric kind="inclusion"><Label>Maladie coronaire<Reference class="in brackets">I25.1</Reference> SAI</Label></Rubric>
              </Class>
              <Class code="K76.9" kind="category">
                <Rubric kind="preferred"><Label>Maladie du foie, sans précision</Label></Rubric>
              </Class>
            </ClaML>
            """;

    private static ClamlInclusions parse() throws Exception {
        return ClamlInclusions.parse(new ByteArrayInputStream(CLAML.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void takesOnlyInclusionTermsOfCategories() throws Exception {
        var inclusions = parse();
        assertEquals(List.of("Hypertension (artérielle) (bénigne)", "Tension artérielle élevée"),
                inclusions.forCode("I10"), "whitespace collapsed, preferred and exclusion ignored");
        assertEquals(List.of(), inclusions.forCode("I10-I15"), "blocks are not categories");
    }

    @Test
    void joinsFragmentsAndDropsReferences() throws Exception {
        assertEquals(List.of("Athérome des (artères) coronaires", "Maladie coronaire SAI"),
                parse().forCode("I251"));
    }

    @Test
    void extensionInheritsFromFourCharParentOnly() throws Exception {
        var inclusions = parse();
        assertEquals(inclusions.forCode("I251"), inclusions.forCode("I2510"), "I2510 → I25.1");
        assertEquals(List.of(), inclusions.forCode("I2580"), "I25.8 absent; I25 is too general to inherit");
    }

    @Test
    void collectsThreeCharCategoryNamesOnly() throws Exception {
        var categories = parse().categories();
        assertEquals("Cardiopathie ischémique chronique", categories.get("I25"), "reference dropped");
        assertEquals("Hypertension essentielle (primitive)", categories.get("I10"));
        assertFalse(categories.containsKey("I251"), "subcategories are codes, not headers");
        assertFalse(categories.containsKey("K769"));
        assertEquals(2, categories.size());
        assertEquals(List.of("terme général de la catégorie"), parse().forCode("I25"), "preferred is not a synonym");
    }

    @Test
    void classWithoutInclusionsHasNoSynonyms() throws Exception {
        var inclusions = parse();
        assertEquals(List.of(), inclusions.forCode("K769"));
        assertEquals(List.of(), inclusions.forCode("Z999"), "unknown code");
    }

    @Test
    void cim10ParserAddsSynonymsExceptRepeatedLabel(@TempDir Path dir) throws Exception {
        Path lib = dir.resolve("LIBCIM10MULTI.TXT");
        Files.writeString(lib, String.join("\r\n",
                "I10   |0|OOO|0|HTA ESSENTIELLE|Hypertension essentielle (primitive)",
                "I2510 |0|OOO|0|ATHEROME CORON.|Athérome coronaire",
                "K769  |0|OOO|0|MALADIE DU FOIE, SAI|Maladie du foie, sans précision") + "\r\n",
                StandardCharsets.ISO_8859_1);
        Path claml = dir.resolve("claml.xml");
        Files.writeString(claml, CLAML.replace("Tension artérielle élevée", "hypertension ESSENTIELLE (primitive)"));

        var entries = new Cim10Parser(ClamlInclusions.load(claml)).parse(lib.toString());

        assertEquals(List.of("Hypertension (artérielle) (bénigne)"), entries.get(0).synonyms(),
                "a term equal to the label (ignoring case) is not a synonym");
        assertEquals(List.of("Athérome des (artères) coronaires", "Maladie coronaire SAI"), entries.get(1).synonyms());
        assertEquals(List.of(), entries.get(2).synonyms());
    }
}
