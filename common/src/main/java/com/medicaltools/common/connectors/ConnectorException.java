package com.medicaltools.common.connectors;

// общая ошибка коннекторов: SQLException, IOException и т.п. не выходят за пределы реализации
public class ConnectorException extends RuntimeException {

    private final ConnectorFailure failure;

    // без явного типа — FAILED (например, ошибки SQLite)
    public ConnectorException(String message) {
        this(ConnectorFailure.FAILED, message, null);
    }

    public ConnectorException(String message, Throwable cause) {
        this(ConnectorFailure.FAILED, message, cause);
    }

    public ConnectorException(ConnectorFailure failure, String message) {
        this(failure, message, null);
    }

    public ConnectorException(ConnectorFailure failure, String message, Throwable cause) {
        super(message, cause);
        this.failure = failure;
    }

    public ConnectorFailure failure() {
        return failure;
    }
}
