package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

// выбирает соответствия среди кандидатов в порядке значимости (первое — главное, для CIM-10 это DP);
// пустой список — ничего не подошло
public interface Matcher {
    List<NomenclatureEntry> match(String text, List<NomenclatureEntry> candidates);
}
