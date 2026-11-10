package com.medicaltools.web.dto;

import io.javalin.http.HttpStatus;

// единый формат тела ошибки: {"status":400,"error":"Bad Request","message":"..."}
public record ApiError(int status, String error, String message) {

    public static ApiError of(int status, String message) {
        return new ApiError(status, HttpStatus.forStatus(status).getMessage(), message);
    }
}
