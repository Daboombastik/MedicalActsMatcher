package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.common.prompt.Prompts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

// для CIM-10: сначала LLM выписывает диагнозы словами, потом по каждому ищем кандидатов отдельно и объединяем.
// Эмбеддинг всего документа похож на описание операции, а не на диагнозы, и нужные коды не попадают в topK.
// Сколько диагнозов — решает модель; если она ничего не выписала, ищем по всему тексту, как раньше
public class DiagnosisExtractingRetriever implements CandidateRetriever {

    static final int MAX_DIAGNOSES = 8;
    // маркеры списка, которые модель любит ставить: "- ", "* ", "• ", "1. ", "2) "
    private static final Pattern LIST_MARKER = Pattern.compile("^\\s*(?:[-*•]+|\\d+[.)])\\s*");
    // модель дописывает код, хотя просили без кодов: "Maladie coronarienne (ICD-10: I25.10)", "Occlusion (I25.510)" —
    // для поиска это шум; скобки с обычным текстом не трогаем
    private static final Pattern CODE_NOTE = Pattern.compile("\\s*\\([^)]*(?:(?i:ICD|CIM)|\\b[A-Z]\\d{2})[^)]*\\)");

    private final LlmConnector llm;
    private final CandidateRetriever inner;
    private final int perDiagnosisTopK;

    public DiagnosisExtractingRetriever(LlmConnector llm, CandidateRetriever inner, int perDiagnosisTopK) {
        this.llm = llm;
        this.inner = inner;
        this.perDiagnosisTopK = perDiagnosisTopK;
    }

    @Override
    public List<NomenclatureEntry> retrieve(String text, int topK) {
        List<String> diagnoses = parseDiagnoses(llm.complete(Prompts.CIM10_DIAGNOSES.formatted(text)));
        System.out.println("DIAGNOSES: " + diagnoses);
        if (diagnoses.isEmpty()) {
            return inner.retrieve(text, topK);
        }

        List<List<NomenclatureEntry>> perDiagnosis = new ArrayList<>();
        for (String diagnosis : diagnoses) {
            perDiagnosis.add(inner.retrieve(diagnosis, perDiagnosisTopK));
        }
        return interleave(perDiagnosis, topK);
    }

    // строки ответа → диагнозы: без маркеров списка, приписанных кодов, пустых строк, повторов и "AUCUN"
    static List<String> parseDiagnoses(String answer) {
        return answer.lines()
                .map(line -> LIST_MARKER.matcher(line).replaceFirst(""))
                .map(line -> CODE_NOTE.matcher(line).replaceAll("").strip())
                .filter(line -> !line.isEmpty())
                .filter(line -> !line.toUpperCase(Locale.ROOT).startsWith("AUCUN"))
                .distinct()
                .limit(MAX_DIAGNOSES)
                .toList();
    }

    // по кругу: первые кандидаты всех диагнозов, потом вторые и т.д., без повторов по коду.
    // Так у второстепенного диагноза лучшие кандидаты не вытесняются хвостом списка главного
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
