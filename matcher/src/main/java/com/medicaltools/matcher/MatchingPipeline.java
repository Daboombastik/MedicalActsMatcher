package com.medicaltools.matcher;

import java.util.List;

// текст документа → подходящие коды, сгруппированные по проблемам из текста; пустой список — ничего.
// Порядок — порядок проблем, а не значимость: диагноз выбирает врач
public interface MatchingPipeline {
    List<Finding> match(String text);
}
