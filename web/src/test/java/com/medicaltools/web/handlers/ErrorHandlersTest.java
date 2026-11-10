package com.medicaltools.web.handlers;

import com.medicaltools.common.connectors.ConnectorFailure;
import com.medicaltools.web.dto.ApiError;
import io.javalin.http.HttpStatus;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class ErrorHandlersTest {

    @Test
    void mapsConnectorFailureToHttpStatus() {
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, ErrorHandlers.statusFor(ConnectorFailure.REQUEST_TIMEOUT));
        assertEquals(HttpStatus.GATEWAY_TIMEOUT, ErrorHandlers.statusFor(ConnectorFailure.CONNECTION_TIMEOUT));
        assertEquals(HttpStatus.BAD_GATEWAY, ErrorHandlers.statusFor(ConnectorFailure.HTTP_ERROR));
        assertEquals(HttpStatus.BAD_GATEWAY, ErrorHandlers.statusFor(ConnectorFailure.INVALID_RESPONSE));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ErrorHandlers.statusFor(ConnectorFailure.NOT_REACHABLE));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ErrorHandlers.statusFor(ConnectorFailure.FAILED));
    }

    @Test
    void failureFieldIsOmittedWhenAbsent() {
        JsonMapper mapper = new JsonMapper();
        assertEquals("{\"status\":400,\"error\":\"Bad Request\",\"message\":\"empty\"}",
                mapper.writeValueAsString(ApiError.of(400, "empty")));
        assertTrue(mapper.writeValueAsString(ApiError.of(504, "x", ConnectorFailure.REQUEST_TIMEOUT))
                .contains("\"failure\":\"REQUEST_TIMEOUT\""));
    }
}
