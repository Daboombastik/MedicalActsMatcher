package com.medicaltools.web.handlers;

import com.medicaltools.common.connectors.ConnectorException;
import com.medicaltools.common.connectors.ConnectorFailure;
import com.medicaltools.web.dto.ApiError;
import io.javalin.config.RoutesConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpResponseException;
import io.javalin.http.HttpStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

// превращает исключения в HTTP-ответы с телом ApiError — в одном месте, а не try/catch в каждом handler'е.
// Javalin выбирает обработчик по самому точному классу исключения.
public final class ErrorHandlers {

    private static final Logger log = LoggerFactory.getLogger(ErrorHandlers.class);

    private ErrorHandlers() {}

    public static void register(RoutesConfig routes) {
        // 4xx, брошенные нами или Javalin'ом (BadRequestResponse, NotFoundResponse, ...): виноват клиент
        routes.exception(HttpResponseException.class, (e, ctx) -> {
            log.warn("{} {} -> {}: {}", ctx.method(), ctx.path(), e.getStatus(), e.getMessage());
            respond(ctx, e.getStatus(), e.getMessage());
        });

        // сбой зависимости (Ollama, база): сервер жив, код ответа зависит от того, что именно сломалось
        routes.exception(ConnectorException.class, (e, ctx) -> {
            int status = statusFor(e.failure()).getCode();
            log.error("{} {} -> {}: {}", ctx.method(), ctx.path(), status, e.getMessage(), e);
            ctx.status(status).json(ApiError.of(status, e.getMessage(), e.failure()));
        });

        // всё остальное — баг: полный stack trace в лог, клиенту без подробностей
        routes.exception(Exception.class, (e, ctx) -> {
            log.error("{} {} -> 500: unexpected error", ctx.method(), ctx.path(), e);
            respond(ctx, HttpStatus.INTERNAL_SERVER_ERROR.getCode(), "Internal server error");
        });
    }

    // соответствие "что сломалось у зависимости" → HTTP-код нашего API. Живёт в web, а не в enum:
    // common не должен знать, как устроен наш HTTP-ответ
    static HttpStatus statusFor(ConnectorFailure failure) {
        return switch (failure) {
            // зависимость не ответила вовремя
            case CONNECTION_TIMEOUT, REQUEST_TIMEOUT -> HttpStatus.GATEWAY_TIMEOUT;               // 504
            // зависимость ответила, но ошибкой или мусором
            case HTTP_ERROR, INVALID_RESPONSE -> HttpStatus.BAD_GATEWAY;                          // 502
            // зависимость недоступна или запрос сорвался
            case NOT_REACHABLE, INTERRUPTED, FAILED -> HttpStatus.SERVICE_UNAVAILABLE;           // 503
        };
    }

    private static void respond(Context ctx, int status, String message) {
        ctx.status(status).json(ApiError.of(status, message));
    }
}
