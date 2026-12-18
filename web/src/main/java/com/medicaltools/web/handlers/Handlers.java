package com.medicaltools.web.handlers;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.matcher.Finding;
import com.medicaltools.matcher.ItemExtractor;
import com.medicaltools.matcher.MatchingPipeline;
import com.medicaltools.matcher.SourceLocator;
import com.medicaltools.matcher.SuggestingPipeline;
import com.medicaltools.web.dto.MatchRequest;
import com.medicaltools.web.dto.MatchResponse;
import com.medicaltools.web.dto.ProblemsResponse;
import com.medicaltools.web.dto.SearchRequest;
import io.javalin.http.BadRequestResponse;
import io.javalin.http.Context;
import io.javalin.http.HttpResponseException;
import io.javalin.http.HttpStatus;
import io.javalin.http.NotFoundResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// HTTP-слой: разбирает и проверяет запрос, вызывает pipeline, формирует ответ.
// Ошибки не ловит — бросает исключения, а в JSON с нужным кодом их превращает ErrorHandlers.
public final class Handlers {

    private static final Logger log = LoggerFactory.getLogger(Handlers.class);

    // окно модели — 8192 токена (OllamaLlmConnector.CONTEXT_TOKENS) на промпт, текст и ответ; токен — около 3 знаков.
    // Меняете — поменяйте и MAX_TEXT_LENGTH в app.js
    static final int MAX_TEXT_LENGTH = 20_000;

    // строк проблем в одном запросе поиска и длина строки: врач правит список руками, больше — явно не то
    static final int MAX_PROBLEMS = ItemExtractor.MAX_ITEMS;
    static final int MAX_PROBLEM_LENGTH = SuggestingPipeline.MAX_PROBLEM_LENGTH;

    // пайплайны только для номенклатур, которые есть в базе; entries — сколько записей с эмбеддингами
    private final Map<Nomenclature, MatchingPipeline> pipelines;
    private final Map<Nomenclature, Integer> entries;
    // CIM-10 в два шага (проблемы → коды); null — CIM-10 не загружена или коды выбирает LLM
    private final SuggestingPipeline cim10Suggestions;
    private final CorrectionLog corrections;
    // названия категорий по номенклатуре (CIM-10: S00 → …), заголовки групп кодов; может не быть
    private final Map<Nomenclature, Map<String, String>> categories;

    public Handlers(Map<Nomenclature, MatchingPipeline> pipelines, Map<Nomenclature, Integer> entries,
                    Map<Nomenclature, Map<String, String>> categories, CorrectionLog corrections) {
        this.pipelines = new EnumMap<>(pipelines);
        this.entries = new EnumMap<>(entries);
        this.categories = Map.copyOf(categories);
        this.cim10Suggestions = pipelines.get(Nomenclature.CIM10) instanceof SuggestingPipeline s ? s : null;
        this.corrections = corrections;
    }

    // {"status":"ok","entries":{"CCAM":8261,"CIM10":40419}}
    public void healthCheck(Context ctx) {
        ctx.json(Map.of("status", "ok", "entries", entries));
    }

    // разобранный и проверенный запрос
    record Request(String text, Nomenclature nomenclature) {}

    public void match(Context ctx) {
        Request request = readRequest(ctx);
        Nomenclature nomenclature = request.nomenclature();
        MatchingPipeline pipeline = pipelines.get(nomenclature);
        if (pipeline == null) {
            // номенклатура не импортирована (нет файла / не запускали ImportMain + EmbedMain) — проблема сервера
            throw new HttpResponseException(HttpStatus.SERVICE_UNAVAILABLE.getCode(),
                    nomenclature + " is not loaded on this server");
        }
        log.info("Matching {} chars against {}", request.text().length(), nomenclature);
        log.debug("Text: {}", request.text());   // медицинский текст — только на уровне debug

        List<Finding> found = pipeline.match(request.text());
        if (found.isEmpty()) {
            throw new NotFoundResponse("No matching " + nomenclature + " code found");
        }
        MatchResponse response = MatchResponse.from(nomenclature, found, categories.getOrDefault(nomenclature, Map.of()));
        log.info("Matched {}: {} code(s)", nomenclature, response.codes().size());
        log.debug("Codes: {}", response.codes());   // коды — это диагнозы пациента
        ctx.json(response);
    }

    // шаг 1 CIM-10: {"text": "..."} → {"problems": [{"problem", "source", "start", "end"}], "truncated"}. Медленно (LLM). Пустой список — не ошибка:
    // врач может дописать проблемы сам
    public void problems(Context ctx) {
        SuggestingPipeline pipeline = requireSuggestions();
        Request request = readRequest(ctx);
        log.info("Extracting CIM10 problems from {} chars", request.text().length());
        log.debug("Text: {}", request.text());
        SuggestingPipeline.Extraction extraction = pipeline.extract(request.text());
        List<ProblemsResponse.Item> problems = extraction.problems().stream()
                .map(p -> SourceLocator.locate(request.text(), p.source())
                        .map(span -> new ProblemsResponse.Item(p.problem(), p.source(), span.start(), span.end()))
                        .orElseGet(() -> new ProblemsResponse.Item(p.problem(), p.source(), null, null)))
                .toList();
        log.info("Extracted {} problem(s), {} not found in the text", problems.size(),
                problems.stream().filter(p -> p.start() == null).count());
        ctx.json(new ProblemsResponse(problems, extraction.truncated()));
    }

    // шаг 2 CIM-10: {"problems": [...], "proposed": [...]} → MatchResponse. Без LLM, быстро.
    // Отличия problems от proposed (правки врача) — в журнал, для пополнения словаря
    public void search(Context ctx) {
        SuggestingPipeline pipeline = requireSuggestions();
        SearchRequest request = readProblems(ctx);
        List<String> problems = checked(request.problems(), "problems");
        if (request.proposed() != null) {
            corrections.record(request.proposed().stream().filter(p -> p != null).toList(), problems);
        }
        List<Finding> found = pipeline.search(problems);
        if (found.isEmpty()) {
            throw new NotFoundResponse("No matching CIM10 code found");
        }
        ctx.json(MatchResponse.from(Nomenclature.CIM10, found, categories.getOrDefault(Nomenclature.CIM10, Map.of())));
    }

    // врач удалил строки, выписанные моделью: {"proposed": [...]} → в журнал ("предложено → пусто"), ответ 204
    public void removed(Context ctx) {
        corrections.record(checked(readProblems(ctx).proposed(), "proposed"), List.of());
        ctx.status(HttpStatus.NO_CONTENT);
    }

    private static SearchRequest readProblems(Context ctx) {
        if (!(ctx.contentType() == null ? "" : ctx.contentType().toLowerCase()).startsWith("application/json")) {
            throw new HttpResponseException(HttpStatus.UNSUPPORTED_MEDIA_TYPE.getCode(),
                    "Content-Type must be application/json");
        }
        return parseJson(ctx, SearchRequest.class, EXPECTED_SEARCH_BODY);
    }

    // строки без пустых; нет ни одной, слишком много или слишком длинные — 400
    private static List<String> checked(List<String> lines, String field) {
        List<String> problems = lines == null ? List.of()
                : lines.stream().filter(p -> p != null && !p.isBlank()).map(String::strip).toList();
        if (problems.isEmpty()) {
            throw new BadRequestResponse("Field '" + field + "' is missing or has no non-empty line");
        }
        if (problems.size() > MAX_PROBLEMS) {
            throw new BadRequestResponse("Too many problems: " + problems.size() + ", max " + MAX_PROBLEMS);
        }
        if (problems.stream().anyMatch(p -> p.length() > MAX_PROBLEM_LENGTH)) {
            throw new BadRequestResponse("A problem line is longer than " + MAX_PROBLEM_LENGTH + " chars");
        }
        return problems;
    }

    private SuggestingPipeline requireSuggestions() {
        if (cim10Suggestions == null) {
            throw new HttpResponseException(HttpStatus.SERVICE_UNAVAILABLE.getCode(),
                    "CIM10 suggestions are not available on this server (CIM10 not loaded or CIM10_CODE_CHOICE=llm)");
        }
        return cim10Suggestions;
    }

    // JSON: {"text": "...", "nomenclature": "CIM10"}; text/plain: тело — текст, номенклатура — ?nomenclature=CIM10.
    // Без номенклатуры — CCAM
    private static Request readRequest(Context ctx) {
        String contentType = ctx.contentType() == null ? "" : ctx.contentType().toLowerCase();
        String text;
        Nomenclature nomenclature;
        if (contentType.startsWith("application/json")) {
            MatchRequest json = parseJson(ctx);
            text = json.text();
            nomenclature = parseNomenclature(json.nomenclature());
        } else if (contentType.startsWith("text/plain")) {
            text = ctx.body();
            nomenclature = parseNomenclature(ctx.queryParam("nomenclature"));
        } else {
            throw new HttpResponseException(HttpStatus.UNSUPPORTED_MEDIA_TYPE.getCode(),
                    "Content-Type must be application/json or text/plain, got: "
                            + (contentType.isEmpty() ? "none" : contentType));
        }

        if (text == null || text.isBlank()) {
            throw new BadRequestResponse("Field 'text' is missing or empty");
        }
        if (text.length() > MAX_TEXT_LENGTH) {
            throw new HttpResponseException(HttpStatus.CONTENT_TOO_LARGE.getCode(),
                    "Text is too long: " + text.length() + " chars, max " + MAX_TEXT_LENGTH);
        }
        return new Request(text.strip(), nomenclature);
    }

    // регистр и дефис не важны ("cim-10" → CIM10); не указана → CCAM, как до появления CIM-10
    static Nomenclature parseNomenclature(String raw) {
        if (raw == null || raw.isBlank()) return Nomenclature.CCAM;
        String name = raw.strip().toUpperCase(Locale.ROOT).replace("-", "");
        try {
            return Nomenclature.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new BadRequestResponse("Unknown nomenclature '" + raw + "', expected one of "
                    + Arrays.toString(Nomenclature.values()));
        }
    }

    // кривой JSON — ошибка клиента (400), а не сервера (500): переводим исключение Jackson
    // в понятное сообщение с номером строки и колонки, без внутренностей Jackson
    private static final String EXPECTED_BODY =
            "Request body must be a JSON object: {\"text\": \"...\", \"nomenclature\": \"CCAM\" | \"CIM10\"}";

    private static final String EXPECTED_SEARCH_BODY =
            "Request body must be a JSON object: {\"problems\": [\"...\"], \"proposed\": [\"...\"]}";

    private static MatchRequest parseJson(Context ctx) {
        return parseJson(ctx, MatchRequest.class, EXPECTED_BODY);
    }

    private static <T> T parseJson(Context ctx, Class<T> type, String expectedBody) {
        T request;
        try {
            request = ctx.bodyAsClass(type);
        } catch (Exception e) {
            String jacksonMessage = describe(e);
            // не ошибка Jackson (например, тело "null" — Javalin сам отказывается вернуть null)
            throw new BadRequestResponse(jacksonMessage == null ? expectedBody : "Invalid JSON: " + jacksonMessage);
        }
        if (request == null) {
            throw new BadRequestResponse(expectedBody);
        }
        return request;
    }

    // сообщение Jackson с позицией ошибки, или null, если причина не в Jackson
    private static String describe(Exception e) {
        // Javalin может завернуть исключение Jackson — ищем его в цепочке причин
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof JacksonException je) {
                String message = je.getOriginalMessage();
                if (je.getLocation() != null) {
                    message += " (line " + je.getLocation().getLineNr()
                            + ", column " + je.getLocation().getColumnNr() + ")";
                }
                if (message.contains("CTRL-CHAR")) {
                    message += ". Line breaks inside a JSON string must be escaped as \\n"
                            + " — or send the raw text with Content-Type: text/plain";
                }
                return message;
            }
        }
        return null;
    }
}
