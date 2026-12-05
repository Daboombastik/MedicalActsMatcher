package com.medicaltools.web.dto;

import java.util.List;

// шаг 1 CIM-10: проблемы из текста в терминах классификации, по строке на проблему; врач их правит
public record ProblemsResponse(List<String> problems) {}
