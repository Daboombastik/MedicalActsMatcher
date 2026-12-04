package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

// LLM выписывает из документа короткими фразами, что кодировать (диагнозы для CIM-10, акты для CCAM),
// по фразе на строку, главное первым. Сколько фраз — решает модель
public class ItemExtractor {

    // проблем в тексте может быть много (CIM-10: каждой нужен свой код), но не бесконечно
    static final int MAX_ITEMS = 15;
    // маркеры списка, которые модель любит ставить: "- ", "* ", "• ", "1. ", "2) "
    private static final Pattern LIST_MARKER = Pattern.compile("^\\s*(?:[-*•]+|\\d+[.)])\\s*");
    // модель дописывает код, хотя просили без кодов: "Maladie coronarienne (ICD-10: I25.10)", "Occlusion (I25.510)",
    // "Angioplastie (CCAM DDAF006)" — для поиска это шум; скобки с обычным текстом не трогаем
    private static final Pattern CODE_NOTE = Pattern.compile(
            "\\s*\\([^)]*(?:(?i:ICD|CIM|CCAM)|\\b[A-Z]\\d{2}|\\b[A-Z]{4}\\d{3})[^)]*\\)");

    // gemma3 иногда повторяет закрывающий тег из промпта: "</texte>"
    private static final Pattern MARKUP = Pattern.compile("</?\\w+>");

    private final LlmConnector llm;
    private final String prompt;

    // prompt — с одним %s для текста документа (Prompts.CIM10_DIAGNOSES, Prompts.CCAM_ACTS)
    public ItemExtractor(LlmConnector llm, String prompt) {
        this.llm = llm;
        this.prompt = prompt;
    }

    public List<String> extract(String text) {
        List<String> items = parseItems(llm.complete(prompt.formatted(text)));
        System.out.println("EXTRACTED: " + items);
        return items;
    }

    // строки ответа → фразы для поиска: без маркеров списка, приписанных кодов, пустых строк, повторов и "AUCUN"
    static List<String> parseItems(String answer) {
        return answer.lines()
                .map(line -> LIST_MARKER.matcher(line).replaceFirst(""))
                .map(line -> CODE_NOTE.matcher(line).replaceAll("").strip())
                .filter(line -> !line.isEmpty())
                .filter(line -> !MARKUP.matcher(line).matches())
                .filter(line -> !line.toUpperCase(Locale.ROOT).startsWith("AUCUN"))
                .distinct()
                .limit(MAX_ITEMS)
                .toList();
    }
}
