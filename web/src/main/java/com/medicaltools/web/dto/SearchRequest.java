package com.medicaltools.web.dto;

import java.util.List;

// шаг 2 CIM-10: problems — строки после правки врача, по ним ищем коды.
// proposed — что предложила программа (ответ /api/cim10/problems), необязательно: по разнице пишется журнал правок.
// /api/cim10/removed использует только proposed
public record SearchRequest(List<String> problems, List<String> proposed) {}
