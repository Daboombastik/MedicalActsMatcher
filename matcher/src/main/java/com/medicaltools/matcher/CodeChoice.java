package com.medicaltools.matcher;

import java.util.Arrays;
import java.util.Locale;

// кто выбирает коды CIM-10 из кандидатов поиска (CIM10_CODE_CHOICE):
//   DOCTOR — врачу показываются кандидаты по каждой проблеме, LLM только выписывает проблемы.
//            qwen3 4B выбирала уверенно и опасно неверно (S06.4 для гематомы орбиты, I66.0 для окклюзии коронарной);
//   LLM    — модель сама выбирает до 3 кодов на проблему (PerItemPipeline): для сравнения через EvalMain,
//            например с более сильной моделью
public enum CodeChoice {
    DOCTOR, LLM;

    public static CodeChoice parse(String value) {
        try {
            return valueOf(value.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown code choice '" + value + "', expected one of "
                    + Arrays.toString(values()).toLowerCase(Locale.ROOT), e);
        }
    }
}
