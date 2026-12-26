package com.example.store.order.services;

import com.example.store.order.dtos.*;
import com.example.store.order.entities.OrderItem;
import com.example.store.order.entities.OrderStatus;
import com.example.store.order.exceptions.ConflictException;
import com.example.store.order.exceptions.EntityNotFoundException;
import com.example.store.order.exceptions.ReservationConflictException;
import com.example.store.order.repositories.OrderRepository;
import com.example.store.order.entities.Order;
import com.example.store.order.helpers.OrderMapper;
import com.example.store.order.restClients.InventoryRestClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.hibernate.internal.util.collections.ArrayHelper.forEach;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {

    private final OrderMapper orderMapper;
    private final OrderRepository orderRepository;
    private final InventoryRestClient restClient;

    public OrderResponse getOrderById(Long id){
        Optional<Order> order = orderRepository.findByIdWithItems(id);
        if(order.isPresent()){
            return orderMapper.toOrderResponse(order.get());
        } else {
            throw new EntityNotFoundException("Order not found for id : " + id);
        }
    }


    public OrderResponse createOrder(CreateOrderRequest request) {
        Order order = new Order();
        order.setTotalAmount(BigDecimal.ZERO);

        for(OrderItemRequest item: request.orderItems()){
            ProductResponse productResponse = restClient.getProductById(item.productId());
            order.addItem(new OrderItem(item.productId(),item.quantity(),productResponse.price()));
            order.setTotalAmount(order.getTotalAmount().add(productResponse.price().multiply(BigDecimal.valueOf(item.quantity()))));
        }
        order.setStatus(OrderStatus.PENDING);
        order = orderRepository.save(order);

        return orderMapper.toOrderResponse(processReservation(order));
    }

    public void reconcilePendingOrders() {
        List<Order> orders = orderRepository.findByStatusAndStatusUpdatedAtBefore(OrderStatus.PENDING, LocalDateTime.now().minusMinutes(2L));

        for (Order order : orders) {
            try {
                processReservation(order);
            } catch(Exception e){
                log.error("Reconciliation failed for order : "+ order.getId(),e);
            }
        }
    }

    private Order processReservation(Order order) {
        CreateReservationRequest reservationRequest = orderMapper.toReservationRequest(order);

        ReservationResult reservationResult;

        Long orderId = order.getId();

        try {
             reservationResult = restClient.reserveProducts(reservationRequest);

        } catch (EntityNotFoundException | ReservationConflictException e) {
            orderRepository.updateOrderStatus(orderId, OrderStatus.PENDING, OrderStatus.FAILED);
            throw e;
        } catch (ConflictException e){
            order = orderRepository.findByIdWithItems(orderId)
                    .orElseThrow(() -> new EntityNotFoundException("No order found for id : " + orderId));
            if(!order.getStatus().equals(OrderStatus.PENDING)){
                log.error("Order is not pending");
            }
            throw e;
        }

        int updatedRows = orderRepository.updateOrderStatus(orderId, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        if(updatedRows == 0){
            Order updatedOrder = orderRepository.findByIdWithItems(orderId)
                    .orElseThrow(() -> new EntityNotFoundException("No order found for id : " + orderId));
            OrderStatus orderStatus = updatedOrder.getStatus();

            if(reservationResult.result()) {
                if (orderStatus == OrderStatus.CONFIRMED) {
                    log.info("Order confirmed by another thread");
                }
                if (orderStatus == OrderStatus.CANCELLED || orderStatus == OrderStatus.FAILED) {
                    log.info("Order cancelled by another request, triggering compensation");
                    restClient.releaseProducts(orderId);
                }
            }
        }

        return orderRepository.findByIdWithItems(orderId).orElseThrow(()->new EntityNotFoundException("No order found for id : " + orderId));
    }

    private Order processCancellation(Order order){
        Long orderId = order.getId();
        restClient.releaseProducts(orderId);
        int result = orderRepository.updateOrderStatus(orderId,OrderStatus.CANCELLATION_PENDING, OrderStatus.CANCELLED);
        if(result == 0) {
            log.warn("Cancellation status transition skipped for order: {}",
                    orderId);
        }
        return orderRepository.findByIdWithItems(orderId).orElseThrow(() -> new EntityNotFoundException("No order found for id : " + orderId));
    }

    public OrderResponse cancelOrder(Long orderId){
        Order order = orderRepository.findByIdWithItems(orderId).orElseThrow(() -> new EntityNotFoundException("No order found for id : " + orderId));
        if(OrderStatus.CONFIRMED == order.getStatus()){
            int result = orderRepository.updateOrderStatus(orderId, OrderStatus.CONFIRMED, OrderStatus.CANCELLATION_PENDING);
            if (result == 1) {
                return orderMapper.toOrderResponse(
                        processCancellation(order)
                );
            }
            order = orderRepository.findByIdWithItems(orderId)
                    .orElseThrow(() -> new EntityNotFoundException(
                            "No order found for id : " + orderId
                    ));

        }
        if(OrderStatus.CANCELLATION_PENDING == order.getStatus()){
            return orderMapper.toOrderResponse(processCancellation(order));
        }
        if(OrderStatus.CANCELLED == order.getStatus()){
            return orderMapper.toOrderResponse(order);
        }
        throw new ConflictException("");

    }

    public void reconcileCancellationPendingOrders(){
        List<Order> orders = orderRepository.findByStatusAndStatusUpdatedAtBefore(OrderStatus.CANCELLATION_PENDING, LocalDateTime.now().minusMinutes(2L));

        for (Order order : orders) {
            try {
                processCancellation(order);
            } catch(Exception e){
                log.error("Reconciliation failed for order : "+ order.getId(),e);
            }
        }
    }
}
