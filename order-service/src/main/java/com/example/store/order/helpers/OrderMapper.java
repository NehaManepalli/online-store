package com.example.store.order.helpers;

import com.example.store.order.dtos.CreateReservationRequest;
import com.example.store.order.dtos.OrderItemResponse;
import com.example.store.order.dtos.OrderResponse;
import com.example.store.order.dtos.ReservationItem;
import com.example.store.order.entities.Order;
import com.example.store.order.entities.OrderItem;
import org.springframework.stereotype.Component;

@Component
public class OrderMapper {

    public OrderItemResponse toOrderItemResponse(OrderItem item){
        return new OrderItemResponse(item.getProductId(), item.getQuantity(), item.getUnitPrice());
    }

    public OrderResponse toOrderResponse(Order order){
        return new OrderResponse(order.getId(),
                order.getStatus(),
                order.getTotalAmount(),
                order.getCreatedAt(),
                order.getItems().stream().map(this::toOrderItemResponse).toList());
    }

    public ReservationItem toReservationItem(OrderItem orderItem){
        return new ReservationItem(orderItem.getProductId(),orderItem.getQuantity());
    }

    public CreateReservationRequest toReservationRequest(Order order){
        return new CreateReservationRequest(order.getId(),order.getItems().stream().map(this::toReservationItem).toList());
    }
}
