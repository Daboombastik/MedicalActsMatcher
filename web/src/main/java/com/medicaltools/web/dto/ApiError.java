package com.medicaltools.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.medicaltools.common.connectors.ConnectorFailure;
import io.javalin.http.HttpStatus;

// единый формат тела ошибки: {"status":400,"error":"Bad Request","message":"..."}
// у ошибок коннекторов есть ещё "failure":"REQUEST_TIMEOUT" — по нему фронт показывает текст на французском,
// у остальных ошибок поле не выводится вовсе (а не "failure":null)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(int status, String error, String message, ConnectorFailure failure) {

    public static ApiError of(int status, String message) {
        return of(status, message, null);
    }

    public static ApiError of(int status, String message, ConnectorFailure failure) {
        return new ApiError(status, HttpStatus.forStatus(status).getMessage(), message, failure);
    }
}
