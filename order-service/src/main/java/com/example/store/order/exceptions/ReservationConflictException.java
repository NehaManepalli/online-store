package com.example.store.order.exceptions;

import lombok.Getter;

@Getter
public class ReservationConflictException extends RuntimeException {
    String errorCode;
    public ReservationConflictException(String message) {
        super(message);
    }
    public ReservationConflictException(String message, String errorCode) {
        super(message);
        this.errorCode = errorCode;
    }
    public ReservationConflictException(String message, Throwable cause){
        super(message,cause);
    }
}
