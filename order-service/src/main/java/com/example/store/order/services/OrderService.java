package com.example.store.order.services;

import com.example.store.order.dtos.*;
import com.example.store.order.entities.OrderItem;
import com.example.store.order.entities.OrderStatus;
import com.example.store.order.exceptions.*;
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

    private Order getOrderOrThrow(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new EntityNotFoundException(
                        "Order not found for id: " + orderId));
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

    private void processFailure(Long orderId) {
        restClient.releaseProducts(orderId);
        int updatedRows = orderRepository.updateOrderStatus(
                orderId, OrderStatus.FAILURE_PENDING, OrderStatus.FAILED);
        if(updatedRows == 0){
            log.info("Order {} is not longer in FAILURE_PENDING state", orderId);
        }
    }

    private Order processReservation(Order order) {
        CreateReservationRequest reservationRequest = orderMapper.toReservationRequest(order);

        ReservationResult reservationResult;

        Long orderId = order.getId();

        try {
            reservationResult = restClient.reserveProducts(reservationRequest);

        } catch (EntityNotFoundException e) {
            orderRepository.updateOrderStatus(orderId, OrderStatus.PENDING, OrderStatus.FAILED);
            throw e;
        } catch (ReservationConflictException e) {
            if ("INSUFFICIENT_STOCK".equals(e.getErrorCode())) {
                orderRepository.updateOrderStatus(orderId, OrderStatus.PENDING, OrderStatus.FAILED);
                throw e;
            }
            else if ("DUPLICATE_RESERVATION".equals(e.getErrorCode())) {
                log.info("Duplicate reservation is in progress");
                throw e;
            }
            else if ("RESERVATION_PAYLOAD_MISMATCH".equals(e.getErrorCode())) {
                log.info("Request mismatch with existing reservation");

                OrderStatus orderStatus = getOrderOrThrow(orderId).getStatus();
                if(OrderStatus.PENDING.equals(orderStatus)){
                    log.info("Current order status is PENDING, initiating compensating action");
                    int updateRows = orderRepository.updateOrderStatus(orderId, OrderStatus.PENDING, OrderStatus.FAILURE_PENDING);
                    if(updateRows == 1) {
                        processFailure(orderId);
                    }
                }
                throw new InvalidRequestException(e.getMessage(), e.getErrorCode());

            }
            else if ("RESERVATION_RELEASED".equals(e.getErrorCode())) {
                OrderStatus orderStatus = getOrderOrThrow(orderId).getStatus();
                String message = "Reservation was requested for already released reservation";

                if (orderStatus.equals(OrderStatus.CANCELLED) || orderStatus.equals(OrderStatus.CANCELLATION_PENDING) || orderStatus.equals(OrderStatus.FAILED)) {
                    message = "Order status is changed by another request, current order status is " + orderStatus;
                }
                else if (orderStatus.equals(OrderStatus.CONFIRMED)) {
                    message = "Order status is confirmed but reservation returned conflict";
                }
                else if (orderStatus.equals(OrderStatus.PENDING)) {
                    message = "Order status is pending but reservation is already released";
                    orderRepository.updateOrderStatus(orderId, OrderStatus.PENDING, OrderStatus.FAILED);
                }
                log.info(message);
                throw new ConflictException(message);
            }
            throw e;
        }

        if (!reservationResult.result()) {
            String message = "Unexpected reservation result for order : " + orderId;
            log.info(message);
            throw new InventoryServiceException(message);
        }

        int updatedRows = orderRepository.updateOrderStatus(orderId, OrderStatus.PENDING, OrderStatus.CONFIRMED);
        if (updatedRows == 0) {
            Order updatedOrder = getOrderOrThrow(orderId);
            OrderStatus orderStatus = updatedOrder.getStatus();

            if (orderStatus == OrderStatus.CONFIRMED) {
                log.info("Order confirmed by another thread");
            }
            if (orderStatus == OrderStatus.CANCELLED || orderStatus == OrderStatus.FAILED) {
                log.info("Order cancelled by another request, triggering compensation");
                restClient.releaseProducts(orderId);
            }

        }

        return getOrderOrThrow(orderId);
    }

    private Order processCancellation(Order order){
        Long orderId = order.getId();
        restClient.releaseProducts(orderId);
        int result = orderRepository.updateOrderStatus(orderId,OrderStatus.CANCELLATION_PENDING, OrderStatus.CANCELLED);
        if(result == 0) {
            log.warn("Cancellation status transition skipped for order: {}",
                    orderId);
        }
        return getOrderOrThrow(orderId);
    }

    public OrderResponse cancelOrder(Long orderId){
        Order order = getOrderOrThrow(orderId);
        if(OrderStatus.CONFIRMED == order.getStatus()){
            int result = orderRepository.updateOrderStatus(orderId, OrderStatus.CONFIRMED, OrderStatus.CANCELLATION_PENDING);
            if (result == 1) {
                return orderMapper.toOrderResponse(
                        processCancellation(order)
                );
            }
            order = getOrderOrThrow(orderId);

        }
        if(OrderStatus.CANCELLATION_PENDING == order.getStatus()){
            return orderMapper.toOrderResponse(processCancellation(order));
        }
        if(OrderStatus.CANCELLED == order.getStatus()){
            return orderMapper.toOrderResponse(order);
        }
        throw new ConflictException(
                "Cannot cancel order in " + order.getStatus() + " state"
        );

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

    public void reconcileFailurePendingOrders(){
        List<Order> orders = orderRepository.findByStatusAndStatusUpdatedAtBefore(OrderStatus.FAILURE_PENDING, LocalDateTime.now().minusMinutes(2L));

        for (Order order : orders) {
            try {
                processFailure(order.getId());
            } catch(Exception e){
                log.error("Failure pending reconciliation failed for order : "+ order.getId(),e);
            }
        }
    }


}
