package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;

// текст документа → коды в порядке значимости (первый — главный, для CIM-10 это DP); пустой список — ничего
public interface MatchingPipeline {
    List<NomenclatureEntry> match(String text);
}
