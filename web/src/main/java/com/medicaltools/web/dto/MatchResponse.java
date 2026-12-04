package com.medicaltools.web.dto;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

// формат ответа API; намеренно без embedding — модель домена и контракт API разделены.
// codes — в порядке значимости: для CIM-10 первый — диагноз principal (DP), дальше associés (DAS);
// для CCAM пока всегда один код. Код показываем как пишут люди: I25.1, а не I251
public record MatchResponse(Nomenclature nomenclature, List<Code> codes) {

    public record Code(String code, String name) {}

    public static MatchResponse from(Nomenclature nomenclature, List<NomenclatureEntry> entries) {
        return new MatchResponse(nomenclature, entries.stream()
                .map(e -> new Code(nomenclature.display(e.code()), e.name()))
                .toList());
    }
}
