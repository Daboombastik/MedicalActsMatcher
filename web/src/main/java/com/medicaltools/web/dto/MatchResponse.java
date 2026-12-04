package com.medicaltools.web.dto;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.matcher.Finding;

import java.util.List;

// формат ответа API; намеренно без embedding — модель домена и контракт API разделены.
// findings — проблемы из текста и подходящие им коды (подсказки, диагноз выбирает врач); problem == null — без группировки
// (CCAM). codes — все коды подряд, без повторов. Код показываем как пишут люди: I25.1, а не I251
public record MatchResponse(Nomenclature nomenclature, List<Group> findings, List<Code> codes) {

    public record Code(String code, String name) {}

    public record Group(String problem, List<Code> codes) {}

    public static MatchResponse from(Nomenclature nomenclature, List<Finding> findings) {
        return new MatchResponse(nomenclature,
                findings.stream().map(f -> new Group(f.problem(), codes(nomenclature, f.codes()))).toList(),
                codes(nomenclature, Finding.allCodes(findings)));
    }

    private static List<Code> codes(Nomenclature nomenclature, List<NomenclatureEntry> entries) {
        return entries.stream().map(e -> new Code(nomenclature.display(e.code()), e.name())).toList();
    }
}
