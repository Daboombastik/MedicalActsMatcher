package com.medicaltools.common.connectors;

// что именно пошло не так у коннектора — тип, а не текст: по нему web выбирает HTTP-код,
// а фронт — сообщение на французском. Ничего не знает про HTTP-коды ответа нашего API: это забота web
public enum ConnectorFailure {
    CONNECTION_TIMEOUT("connection timeout"),
    REQUEST_TIMEOUT("request timeout"),
    NOT_REACHABLE("not reachable (is it running?)"),
    HTTP_ERROR("HTTP error"),
    INVALID_RESPONSE("invalid response"),
    INTERRUPTED("request interrupted"),
    FAILED("request failed");

    private final String description;

    ConnectorFailure(String description) {
        this.description = description;
    }

    // короткое описание для сообщения и логов, на английском
    public String description() {
        return description;
    }
}
