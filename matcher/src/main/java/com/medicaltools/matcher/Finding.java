package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

// проблема из текста и подходящие ей коды — подсказка врачу, окончательный выбор за ним.
// problem == null — коды не привязаны к фразе (CCAM, поиск по всему тексту без извлечения)
public record Finding(String problem, List<NomenclatureEntry> codes) {

    public Finding {
        codes = List.copyOf(codes);
    }

    // все коды подряд, без повторов, в порядке проблем
    public static List<NomenclatureEntry> allCodes(List<Finding> findings) {
        return findings.stream().flatMap(f -> f.codes().stream()).distinct().toList();
    }
}
