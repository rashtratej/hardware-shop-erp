
package com.hardwarestore.erp.common.exception;

import com.hardwarestore.erp.common.api.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler();

    @Test
    void resourceConflictIncludesFieldErrors() {
        ResourceConflictException exception =
                new ResourceConflictException(
                        "Warehouse allocation is invalid",
                        Map.of("allocations", "Allocated quantity must equal received quantity.")
                );

        var response = handler.handleResourceConflict(exception);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());

        ApiResponse<Void> body = response.getBody();
        assertFalse(body.success());
        assertEquals("Warehouse allocation is invalid", body.message());
        assertEquals(
                "Allocated quantity must equal received quantity.",
                body.errors().get("allocations")
        );
    }

    @Test
    void resourceConflictWithoutFieldErrorsRemainsCompatible() {
        var response = handler.handleResourceConflict(
                new ResourceConflictException("Existing conflict")
        );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().errors().isEmpty());
    }

    @Test
    void dataIntegrityViolationReturnsActionableSafeMessage() {
        var response = handler.handleDataIntegrityViolation(
                new DataIntegrityViolationException("internal database detail")
        );

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());

        ApiResponse<Void> body = response.getBody();
        assertFalse(body.success());
        assertTrue(body.message().contains("Possible causes"));
        assertTrue(body.errors().containsKey("request"));
        assertFalse(body.message().contains("internal database detail"));
    }

    @Test
    void malformedRequestReturnsActionableValidationMessage() {
        var response = handler.handleInvalidRequestBody(null);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());

        ApiResponse<Void> body = response.getBody();
        assertFalse(body.success());
        assertTrue(body.message().contains("data types"));
        assertTrue(body.errors().containsKey("request"));
    }
}
