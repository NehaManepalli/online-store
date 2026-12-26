package com.example.store.order.schedulers;

import com.example.store.order.services.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrderReconciliationScheduler {

    private final OrderService orderService;

    @Scheduled(fixedDelay = 60000)
    public void reconcilePendingOrders(){
        orderService.reconcilePendingOrders();
    }

    @Scheduled(fixedDelay = 60000)
    public void reconcileCancellationPendingOrders(){
        orderService.reconcileCancellationPendingOrders();
    }

    @Scheduled(fixedDelay =  60000)
    public void reconcileFailurePendingOrders() { orderService.reconcileFailurePendingOrders();}
}
