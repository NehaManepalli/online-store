package com.example.store.order.dtos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record CreateReservationRequest(
        @NotNull @Positive
        Long orderId,

        @NotEmpty @Valid List<ReservationItem> items
) {
}
