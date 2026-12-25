package com.example.store.order.dtos;

import java.util.List;

public record ReservationResult(boolean result, List<ReservationItem> reservations) {
}