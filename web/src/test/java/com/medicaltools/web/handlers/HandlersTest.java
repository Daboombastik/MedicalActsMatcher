package com.medicaltools.web.handlers;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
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
    void responseListsCodesInOrderWithDisplayFormatAndNoEmbedding() {
        var response = MatchResponse.from(Nomenclature.CIM10, List.of(
                new NomenclatureEntry(Nomenclature.CIM10, "I251", "Cardiopathie artérioscléreuse", new float[]{1}),
                new NomenclatureEntry(Nomenclature.CIM10, "E119", "Diabète sucré de type 2, sans complication", null)));

        assertEquals(
                "{\"nomenclature\":\"CIM10\",\"codes\":["
                        + "{\"code\":\"I25.1\",\"name\":\"Cardiopathie artérioscléreuse\"},"
                        + "{\"code\":\"E11.9\",\"name\":\"Diabète sucré de type 2, sans complication\"}]}",
                new JsonMapper().writeValueAsString(response));
    }
}
