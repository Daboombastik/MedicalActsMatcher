package com.medicaltools.common.model;

import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

// номенклатуры, с которыми умеет работать сервис: CCAM — акты, CIM-10 — диагнозы
public enum Nomenclature {
    CCAM("[A-Z]{4}\\d{3}"),                       // DDAF001
    CIM10("[A-Z]\\d{2}(?:\\.?[0-9A-Z]{1,2})?");   // I25, I25.1, I251; уточнить по файлу ATIH (расширения с "+")

    private final Pattern code;
    private final Pattern inText;

    Nomenclature(String regex) {
        this.code = Pattern.compile(regex);
        // LLM может ответить в нижнем регистре — в тексте ищем без учёта регистра, потом нормализуем
        this.inText = Pattern.compile("\\b" + regex + "\\b", Pattern.CASE_INSENSITIVE);
    }

    // каноническая форма кода: верхний регистр, без точки (как в файлах ATIH и PMSI)
    // в кодах CCAM точек не бывает, поэтому одна реализация подходит обеим номенклатурам
    public static String normalize(String raw) {
        return raw.strip().toUpperCase(Locale.ROOT).replace(".", "");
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
