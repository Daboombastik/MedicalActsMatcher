package com.medicaltools.web.handlers;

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

import java.util.Map;

// HTTP-слой: разбирает и проверяет запрос, вызывает pipeline, формирует ответ.
// Ошибки не ловит — бросает исключения, а в JSON с нужным кодом их превращает ErrorHandlers.
public final class Handlers {

    private static final Logger log = LoggerFactory.getLogger(Handlers.class);

    // ~20 страниц текста; длиннее — почти наверняка не тот файл, а LLM на CPU будет думать минутами
    static final int MAX_TEXT_LENGTH = 50_000;

    private final MatchingPipeline pipeline;
    private final int entries;

    public Handlers(MatchingPipeline pipeline, int entries) {
        this.pipeline = pipeline;
        this.entries = entries;
    }

    public void healthCheck(Context ctx) {
        ctx.json(Map.of("status", "ok", "entries", entries));
    }

    public void match(Context ctx) {
        String text = readText(ctx);
        log.info("Matching text of {} chars", text.length());
        log.debug("Text: {}", text);   // медицинский текст — только на уровне debug

        // пока отдаём один код (CCAM); список кодов в ответе — этап web (PLAN_CIM10.md)
        MatchResponse match = pipeline.match(text).stream()
                .findFirst()
                .map(MatchResponse::from)
                .orElseThrow(() -> new NotFoundResponse("No matching CCAM code found"));

        log.info("Matched {} ({})", match.code(), match.name());
        ctx.json(match);
    }

    private static String readText(Context ctx) {
        String contentType = ctx.contentType() == null ? "" : ctx.contentType().toLowerCase();
        String text;
        if (contentType.startsWith("application/json")) {
            text = parseJson(ctx).text();
        } else if (contentType.startsWith("text/plain")) {
            text = ctx.body();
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
        return text.strip();
    }

    // кривой JSON — ошибка клиента (400), а не сервера (500): переводим исключение Jackson
    // в понятное сообщение с номером строки и колонки, без внутренностей Jackson
    private static final String EXPECTED_BODY = "Request body must be a JSON object: {\"text\": \"...\"}";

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
