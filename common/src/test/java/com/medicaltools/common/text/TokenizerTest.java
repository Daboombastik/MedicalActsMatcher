package com.medicaltools.common.text;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TokenizerTest {

    @Test
    void lowercasesSplitsAndDropsStopWords() {
        assertEquals(
                Set.of("angioplastie", "coronaire", "droite", "stent"),
                Tokenizer.tokenize("Angioplastie de la coronaire droite, avec l'stent"));
    }
}
