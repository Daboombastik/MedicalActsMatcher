package com.medicaltools.common.connectors;

// общая ошибка коннекторов: SQLException, IOException и т.п. не выходят за пределы реализации
public class ConnectorException extends RuntimeException {

    public ConnectorException(String message) {
        super(message);
    }

    public ConnectorException(String message, Throwable cause) {
        super(message, cause);
    }
}
