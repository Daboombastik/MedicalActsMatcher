package com.medicaltools.web.dto;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.matcher.Finding;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

// формат ответа API; намеренно без embedding — модель домена и контракт API разделены.
// findings — проблемы из текста и подходящие им коды (подсказки, диагноз выбирает врач); problem == null — без группировки
// (CCAM). codes — все коды подряд, без повторов. Код показываем как пишут люди: I25.1, а не I251.
// categories — названия трёхзначных категорий показанных кодов ("S00" → "Lésions traumatiques superficielles de la tête"),
// заголовки групп в вебе; пусто для CCAM и для базы без категорий
public record MatchResponse(Nomenclature nomenclature, List<Group> findings, List<Code> codes,
                            Map<String, String> categories) {

    public record Code(String code, String name) {}

    public record Group(String problem, List<Code> codes) {}

    public static MatchResponse from(Nomenclature nomenclature, List<Finding> findings) {
        return from(nomenclature, findings, Map.of());
    }

    public static MatchResponse from(Nomenclature nomenclature, List<Finding> findings, Map<String, String> categoryNames) {
        List<NomenclatureEntry> all = Finding.allCodes(findings);
        Map<String, String> categories = new TreeMap<>();
        for (NomenclatureEntry e : all) {
            if (e.code().length() < 3) continue;
            String category = e.code().substring(0, 3);
            String name = categoryNames.get(category);
            if (name != null) categories.put(category, name);
        }
        return new MatchResponse(nomenclature,
                findings.stream().map(f -> new Group(f.problem(), codes(nomenclature, f.codes()))).toList(),
                codes(nomenclature, all), categories);
    }

    private static List<Code> codes(Nomenclature nomenclature, List<NomenclatureEntry> entries) {
        return entries.stream().map(e -> new Code(nomenclature.display(e.code()), e.name())).toList();
    }
}
