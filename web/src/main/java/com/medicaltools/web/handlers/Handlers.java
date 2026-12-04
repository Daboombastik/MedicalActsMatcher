package com.medicaltools.web.handlers;

import com.medicaltools.common.model.Nomenclature;
import com.medicaltools.common.model.NomenclatureEntry;
import com.medicaltools.matcher.MatchingPipeline;
import com.medicaltools.web.dto.MatchRequest;
import com.medicaltools.web.dto.MatchResponse;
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

    // ~20 страниц текста; длиннее — почти наверняка не тот файл, а LLM на CPU будет думать минутами
    static final int MAX_TEXT_LENGTH = 50_000;

    // пайплайны только для номенклатур, которые есть в базе; entries — сколько записей с эмбеддингами
    private final Map<Nomenclature, MatchingPipeline> pipelines;
    private final Map<Nomenclature, Integer> entries;

    public Handlers(Map<Nomenclature, MatchingPipeline> pipelines, Map<Nomenclature, Integer> entries) {
        this.pipelines = new EnumMap<>(pipelines);
        this.entries = new EnumMap<>(entries);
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

        List<NomenclatureEntry> found = pipeline.match(request.text());
        if (found.isEmpty()) {
            throw new NotFoundResponse("No matching " + nomenclature + " code found");
        }
        MatchResponse response = MatchResponse.from(nomenclature, found);
        log.info("Matched {}: {}", nomenclature, response.codes());
        ctx.json(response);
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

    private static MatchRequest parseJson(Context ctx) {
        MatchRequest request;
        try {
            request = ctx.bodyAsClass(MatchRequest.class);
        } catch (Exception e) {
            String jacksonMessage = describe(e);
            // не ошибка Jackson (например, тело "null" — Javalin сам отказывается вернуть null)
            throw new BadRequestResponse(jacksonMessage == null ? EXPECTED_BODY : "Invalid JSON: " + jacksonMessage);
        }
        if (request == null) {
            throw new BadRequestResponse(EXPECTED_BODY);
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
