package com.medicaltools.matcher;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SourceLocatorTest {

    private static final String TEXT = """
            chute de >1.5 m , tete la premiere en taillant ses haies
            hematome orbito-temporal droit
            douleur generalisée
            patient sous eliquis pour une FA""";

    private static String found(String phrase) {
        return SourceLocator.locate(TEXT, phrase).map(s -> TEXT.substring(s.start(), s.end())).orElse(null);
    }

    @Test
    void findsPhraseDespiteAccentsAndEndings() {
        assertEquals("hematome orbito-temporal droit", found("Hématome orbito-temporal droit"));
        assertEquals("douleur generalisée", found("douleur généralisée"));
        assertEquals("chute de >1.5 m , tete la premiere", found("chute de >1,5 m, tête la première"));
    }

    @Test
    void findsPartlyRewrittenPhrase() {
        // модель видела текст после словаря: "FA" → "fibrillation auriculaire"
        assertEquals("patient sous eliquis pour une", found("patient sous Eliquis (anticoagulant) pour une fibrillation auriculaire"));
    }

    @Test
    void absentPhraseIsNotFound() {
        assertNull(found("fracture ouverte du crâne"), "one word of four is not enough");
        assertNull(found("de la"), "only short words");
        assertNull(found(""));
    }
}
