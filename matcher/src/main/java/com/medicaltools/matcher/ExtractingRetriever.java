package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.NomenclatureEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

// сначала LLM выписывает короткими фразами, что искать (диагнозы для CIM-10, акты для CCAM),
// потом по каждой фразе ищем кандидатов отдельно и объединяем.
// Эмбеддинг всего документа плохо похож на короткие libellés: нужные коды не попадают в topK
// (bge-m3 на длинном тексте особенно). Сколько фраз — решает модель; если она ничего не выписала,
// ищем по всему тексту, как раньше
public class ExtractingRetriever implements CandidateRetriever {

    static final int MAX_ITEMS = 8;
    // маркеры списка, которые модель любит ставить: "- ", "* ", "• ", "1. ", "2) "
    private static final Pattern LIST_MARKER = Pattern.compile("^\\s*(?:[-*•]+|\\d+[.)])\\s*");
    // модель дописывает код, хотя просили без кодов: "Maladie coronarienne (ICD-10: I25.10)", "Occlusion (I25.510)",
    // "Angioplastie (CCAM DDAF006)" — для поиска это шум; скобки с обычным текстом не трогаем
    private static final Pattern CODE_NOTE = Pattern.compile(
            "\\s*\\([^)]*(?:(?i:ICD|CIM|CCAM)|\\b[A-Z]\\d{2}|\\b[A-Z]{4}\\d{3})[^)]*\\)");

    private final LlmConnector llm;
    private final String extractionPrompt;
    private final CandidateRetriever inner;
    private final int perItemTopK;

    // extractionPrompt — с одним %s для текста документа (Prompts.CIM10_DIAGNOSES, Prompts.CCAM_ACTS)
    public ExtractingRetriever(LlmConnector llm, String extractionPrompt, CandidateRetriever inner, int perItemTopK) {
        this.llm = llm;
        this.extractionPrompt = extractionPrompt;
        this.inner = inner;
        this.perItemTopK = perItemTopK;
    }

    @Override
    public List<NomenclatureEntry> retrieve(String text, int topK) {
        List<String> items = parseItems(llm.complete(extractionPrompt.formatted(text)));
        System.out.println("EXTRACTED: " + items);
        if (items.isEmpty()) {
            return inner.retrieve(text, topK);
        }

        List<List<NomenclatureEntry>> perItem = new ArrayList<>();
        for (String item : items) {
            perItem.add(inner.retrieve(item, perItemTopK));
        }
        return interleave(perItem, topK);
    }

    // строки ответа → фразы для поиска: без маркеров списка, приписанных кодов, пустых строк, повторов и "AUCUN"
    static List<String> parseItems(String answer) {
        return answer.lines()
                .map(line -> LIST_MARKER.matcher(line).replaceFirst(""))
                .map(line -> CODE_NOTE.matcher(line).replaceAll("").strip())
                .filter(line -> !line.isEmpty())
                .filter(line -> !line.toUpperCase(Locale.ROOT).startsWith("AUCUN"))
                .distinct()
                .limit(MAX_ITEMS)
                .toList();
    }

    // по кругу: первые кандидаты всех диагнозов, потом вторые и т.д., без повторов по коду.
    // Так у второстепенной фразы (диагноза, акта) лучшие кандидаты не вытесняются хвостом списка главного
    static List<NomenclatureEntry> interleave(List<List<NomenclatureEntry>> lists, int topK) {
        Map<String, NomenclatureEntry> merged = new LinkedHashMap<>();
        int longest = lists.stream().mapToInt(List::size).max().orElse(0);
        for (int rank = 0; rank < longest && merged.size() < topK; rank++) {
            for (List<NomenclatureEntry> list : lists) {
                if (rank < list.size() && merged.size() < topK) {
                    merged.putIfAbsent(list.get(rank).code(), list.get(rank));
                }
            }
        }
        return List.copyOf(merged.values());
    }
}
