package com.example.store.order.dtos;

import java.util.Map;

public record ErrorResponse(
    String message,
    Map<String,String> fieldErrors,
    String errorCode) {
}
