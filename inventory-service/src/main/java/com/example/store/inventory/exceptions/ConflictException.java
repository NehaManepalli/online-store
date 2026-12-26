package com.example.store.inventory.exceptions;

public class ConflictException extends RuntimeException {
    String errorCode;
    public ConflictException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
