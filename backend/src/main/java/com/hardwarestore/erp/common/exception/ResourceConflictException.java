package com.hardwarestore.erp.common.exception;

import java.util.Map;

public class ResourceConflictException extends RuntimeException {

    private final Map<String, String> errors;

    public ResourceConflictException(String message) {
        this(message, Map.of());
    }

    public ResourceConflictException(
            String message,
            Map<String, String> errors
    ) {
        super(message);
        this.errors = errors == null ? Map.of() : Map.copyOf(errors);
    }

    public Map<String, String> getErrors() {
        return errors;
    }
}
