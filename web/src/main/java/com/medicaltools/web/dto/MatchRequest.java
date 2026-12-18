package com.medicaltools.web.dto;

// тело JSON-запроса. nomenclature — строка, а не enum: разбирается так же, как ?nomenclature= у text/plain
// (без учёта регистра и дефиса, "cim-10" → CIM10). Необязательна: старые клиенты шлют только {"text": "..."} → CCAM
public record MatchRequest(String text, String nomenclature) {}
