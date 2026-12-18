package com.medicaltools.web.handlers;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.matcher.Finding;
import com.medicaltools.web.dto.MatchResponse;
import io.javalin.http.BadRequestResponse;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HandlersTest {

    @Test
    void nomenclatureDefaultsToCcam() {
        assertEquals(Nomenclature.CCAM, Handlers.parseNomenclature(null));
        assertEquals(Nomenclature.CCAM, Handlers.parseNomenclature(" "));
    }

    @Test
    void nomenclatureIgnoresCaseAndDash() {
        assertEquals(Nomenclature.CIM10, Handlers.parseNomenclature("CIM10"));
        assertEquals(Nomenclature.CIM10, Handlers.parseNomenclature(" cim-10 "));
        assertEquals(Nomenclature.CCAM, Handlers.parseNomenclature("ccam"));
    }

    @Test
    void unknownNomenclatureIsBadRequestListingValues() {
        var e = assertThrows(BadRequestResponse.class, () -> Handlers.parseNomenclature("ICD10"));
        assertTrue(e.getMessage().contains("ICD10"), e.getMessage());
        assertTrue(e.getMessage().contains("CCAM") && e.getMessage().contains("CIM10"), e.getMessage());
    }

    @Test
    void responseGroupsCodesByProblemWithDisplayFormatAndNoEmbedding() {
        var i251 = new NomenclatureEntry(Nomenclature.CIM10, "I251", "Cardiopathie artérioscléreuse", new float[]{1});
        var r529 = new NomenclatureEntry(Nomenclature.CIM10, "R529", "Douleur, sans précision", null);
        var response = MatchResponse.from(Nomenclature.CIM10, List.of(
                new Finding("Maladie coronarienne", List.of(i251)),
                new Finding("Douleur généralisée", List.of(r529))),
                java.util.Map.of("I25", "Cardiopathie ischémique chronique", "S00", "not shown: no S00 code"));

        assertEquals(
                "{\"nomenclature\":\"CIM10\",\"findings\":["
                        + "{\"problem\":\"Maladie coronarienne\",\"codes\":[{\"code\":\"I25.1\",\"name\":\"Cardiopathie artérioscléreuse\"}]},"
                        + "{\"problem\":\"Douleur généralisée\",\"codes\":[{\"code\":\"R52.9\",\"name\":\"Douleur, sans précision\"}]}],"
                        + "\"codes\":[{\"code\":\"I25.1\",\"name\":\"Cardiopathie artérioscléreuse\"},"
                        + "{\"code\":\"R52.9\",\"name\":\"Douleur, sans précision\"}],"
                        + "\"categories\":{\"I25\":\"Cardiopathie ischémique chronique\"}}",
                new JsonMapper().writeValueAsString(response));
    }
}
