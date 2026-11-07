package com.medicaltools.web.handlers;

import com.medicaltools.common.connectors.ConnectorException;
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

        // Ollama или база недоступны: сервер жив, но зависимость — нет
        routes.exception(ConnectorException.class, (e, ctx) -> {
            log.error("{} {} -> 503: {}", ctx.method(), ctx.path(), e.getMessage(), e);
            respond(ctx, HttpStatus.SERVICE_UNAVAILABLE.getCode(), e.getMessage());
        });

        // всё остальное — баг: полный stack trace в лог, клиенту без подробностей
        routes.exception(Exception.class, (e, ctx) -> {
            log.error("{} {} -> 500: unexpected error", ctx.method(), ctx.path(), e);
            respond(ctx, HttpStatus.INTERNAL_SERVER_ERROR.getCode(), "Internal server error");
        });
    }

    private static void respond(Context ctx, int status, String message) {
        ctx.status(status).json(ApiError.of(status, message));
    }
}
