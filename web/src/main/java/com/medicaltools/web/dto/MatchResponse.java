package com.medicaltools.web.dto;

import com.medicaltools.common.model.NomenclatureEntry;

// формат ответа API; намеренно без embedding — модель домена и контракт API разделены
public record MatchResponse(String code, String name) {

    public static MatchResponse from(NomenclatureEntry entry) {
        return new MatchResponse(entry.code(), entry.name());
    }
}
