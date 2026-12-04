package com.medicaltools.common.model;

import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

// номенклатуры, с которыми умеет работать сервис: CCAM — акты, CIM-10 — диагнозы
public enum Nomenclature {
    CCAM("[A-Z]{4}\\d{3}", 1, 30),                       // DDAF001; один акт на документ
    // I25, I25.1, I251, E1100, W26952, C169+0, B24+0, F03+12: категория из 3 знаков, дальше до 3 цифр
    // или расширение ATIH с "+" (после "+" 1–2 цифры); букв после категории в CIM-10 FR нет
    // topK больше, чем у CCAM: кандидаты нужны под несколько диагнозов, а не под один акт
    CIM10("[A-Z]\\d{2}(?:\\.?(?:\\d{0,2}\\+\\d{1,2}|\\d{1,3}))?", 30, 40);

    private final Pattern code;
    private final Pattern inText;
    private final int maxCodes;
    private final int topK;

    Nomenclature(String regex, int maxCodes, int topK) {
        this.maxCodes = maxCodes;
        this.topK = topK;
        this.code = Pattern.compile(regex);
        // LLM может ответить в нижнем регистре — в тексте ищем без учёта регистра, потом нормализуем
        this.inText = Pattern.compile("\\b" + regex + "\\b", Pattern.CASE_INSENSITIVE);
    }

    // предохранитель на число кодов в ответе: сколько их на самом деле, решает LLM.
    // CIM-10: все подходящие коды по всем проблемам текста (подсказки врачу), CCAM: один акт
    public int maxCodes() {
        return maxCodes;
    }

    // сколько кандидатов retriever отдаёт LLM по умолчанию
    public int topK() {
        return topK;
    }

    // каноническая форма кода: верхний регистр, без точки (как в файлах ATIH и PMSI)
    // в кодах CCAM точек не бывает, поэтому одна реализация подходит обеим номенклатурам
    public static String normalize(String raw) {
        return raw.strip().toUpperCase(Locale.ROOT).replace(".", "");
    }

    // код для показа человеку: в базе CIM-10 хранится без точки (I251), врачи пишут с точкой (I25.1).
    // Точка — после категории из 3 знаков, если дальше цифра; у расширений ATIH вида B24+0 точки нет
    public String display(String code) {
        if (this == CIM10 && code.length() > 3 && Character.isDigit(code.charAt(3))) {
            return code.substring(0, 3) + "." + code.substring(3);
        }
        return code;
    }

    // для парсера: является ли строка целиком кодом этой номенклатуры
    public boolean isCode(String s) {
        return code.matcher(s.strip().toUpperCase(Locale.ROOT)).matches();
    }

    // для LlmMatcher: все коды в тексте в порядке появления, уже нормализованные
    public Stream<String> findCodes(String text) {
        return inText.matcher(text).results().map(r -> normalize(r.group()));
    }
}
