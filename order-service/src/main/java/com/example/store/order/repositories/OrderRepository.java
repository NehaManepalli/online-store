package com.example.store.order.repositories;

import com.example.store.order.entities.Order;
import com.example.store.order.entities.OrderStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order,Long> {

    @Query("SELECT o from Order o LEFT JOIN FETCH o.items where o.id = :id")
    Optional<Order> findByIdWithItems(@Param("id") Long id);

    @EntityGraph(attributePaths = "items")
    List<Order> findByStatusAndCreatedAtBefore(OrderStatus status,LocalDateTime timestamp);

    @Modifying
    @Query("UPDATE Order set status = :status where id = :id and status = :oldStatus")
    int updateOrderStatus(@Param("id") Long orderId, @Param("oldStatus") OrderStatus oldStatus, @Param("status") OrderStatus status);

}
