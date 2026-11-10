package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.List;
import java.util.Optional;

// выбирает одно лучшее соответствие среди кандидатов
public interface Matcher {
    Optional<NomenclatureEntry> match(String text, List<NomenclatureEntry> candidates);
}
