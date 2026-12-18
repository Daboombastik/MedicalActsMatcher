package com.medicaltools.web.dto;

import java.util.List;

// шаг 1 CIM-10: проблемы из текста в терминах классификации, врач их правит.
// source — фраза, из которой LLM выписала проблему; start/end — где она в присланном тексте (после strip),
// null — в тексте не нашлась (знак врачу, что проблема может быть выдумана)
// truncated — модель выписала не всё (длинный список), врача надо предупредить
public record ProblemsResponse(List<Item> problems, boolean truncated) {

    public record Item(String problem, String source, Integer start, Integer end) {}
}
