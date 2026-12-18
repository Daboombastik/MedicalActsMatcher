package com.medicaltools.matcher;

import com.medicaltools.common.model.NomenclatureEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// CIM-10, коды выбирает врач. Два шага, в вебе — две кнопки:
//   problems(text)    — словарь к тексту, LLM выписывает проблемы, словарь к каждой строке. Медленно (LLM).
//                       Строки — в терминах классификации: их видит и правит врач, по ним и ищем;
//   search(problems)  — по каждой строке perProblem кандидатов. Без LLM, около секунды: врач поправил строку — сразу
//                       новые коды.
// Модель кодов не выбирает: она уверенно выбирала опасно неверные (см. CodeChoice).
// Строка извлечения "проблема как в тексте | термин классификации" (Prompts.CIM10_PROBLEMS): берём вторую часть —
// по словам врача поиск промахивался. Без "|" — саму строку
public class SuggestingPipeline implements MatchingPipeline {

    // длиннее — не название проблемы, а абзац модели: обрезаем, чтобы одна строка не сорвала поиск по остальным
    public static final int MAX_PROBLEM_LENGTH = 300;

    private final ItemExtractor extractor;
    private final CandidateRetriever retriever;
    private final int perProblem;
    private final TermDictionary dictionary;

    public SuggestingPipeline(ItemExtractor extractor, CandidateRetriever retriever, int perProblem,
                              TermDictionary dictionary) {
        this.extractor = extractor;
        this.retriever = retriever;
        this.perProblem = perProblem;
        this.dictionary = dictionary;
    }

    public SuggestingPipeline(ItemExtractor extractor, CandidateRetriever retriever, int perProblem) {
        this(extractor, retriever, perProblem, TermDictionary.empty());
    }

    // проблема для поиска и фраза текста, из которой она выписана (левая часть "фраза | термин"; без "|" — вся строка)
    public record Extracted(String problem, String source) {}

    // проблемы без повторов (у повтора остаётся первая фраза); пусто — LLM ничего не нашла
    // truncated — список неполный, врача надо предупредить
    public record Extraction(List<Extracted> problems, boolean truncated) {}

    public Extraction extract(String text) {
        ItemExtractor.Items lines = extractor.extractItems(dictionary.applyToText(text));
        Map<String, Extracted> problems = new LinkedHashMap<>();
        for (String line : lines.items()) {
            String problem = dictionary.applyToProblem(query(line));
            if (problem.length() > MAX_PROBLEM_LENGTH) problem = problem.substring(0, MAX_PROBLEM_LENGTH).strip();
            if (!problem.isEmpty()) problems.putIfAbsent(problem, new Extracted(problem, source(line)));
        }
        return new Extraction(List.copyOf(problems.values()), lines.truncated());
    }

    public List<String> problems(String text) {
        return extract(text).problems().stream().map(Extracted::problem).toList();
    }

    // у каждой проблемы полный список: один код может подходить к двум проблемам, врачу так понятнее
    public List<Finding> search(List<String> problems) {
        List<Finding> findings = new ArrayList<>();
        for (String problem : problems) {
            if (problem.isBlank()) continue;
            List<NomenclatureEntry> candidates = retriever.retrieve(problem.strip(), perProblem);
            if (!candidates.isEmpty()) findings.add(new Finding(problem.strip(), candidates));
        }
        return findings;
    }

    // оба шага разом (API /api/match, EvalMain). Ничего не выписано — кандидаты по всему тексту, без привязки к проблеме
    @Override
    public List<Finding> match(String text) {
        List<String> problems = problems(text);
        if (problems.isEmpty()) {
            List<NomenclatureEntry> candidates = retriever.retrieve(text, perProblem);
            return candidates.isEmpty() ? List.of() : List.of(new Finding(null, candidates));
        }
        return search(problems);
    }

    // "hématome orbitaire | Contusion…" → "hématome orbitaire"
    static String source(String line) {
        int bar = line.indexOf('|');
        return (bar < 0 ? line : line.substring(0, bar)).strip();
    }

    // "hématome orbitaire | Contusion de la région péri-oculaire" → вторая часть; пустая или AUCUN — первая
    static String query(String line) {
        int bar = line.indexOf('|');
        if (bar < 0) return line.strip();
        String shown = line.substring(0, bar).strip();
        String query = line.substring(bar + 1).strip();
        // ministral/qwen пишут "patient sous eliquis pour une FA | AUCUN": искать по слову AUCUN бессмысленно
        if (query.isEmpty() || query.toUpperCase(Locale.ROOT).startsWith("AUCUN")) return shown;
        return query;
    }
}
