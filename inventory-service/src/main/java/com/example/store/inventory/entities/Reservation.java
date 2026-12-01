package com.example.store.inventory.entities;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;

@Entity
@Table(name = "reservations")
@Data
@AllArgsConstructor
public class Reservation {

    public Reservation(Long orderId, Long productId, Integer quantity){
        this.orderId = orderId;
        this.productId = productId;
        this.quantity = quantity;
    }

    public Reservation(Long orderId, Long productId, Integer quantity, ReservationStatus status){
        this.orderId = orderId;
        this.productId = productId;
        this.quantity = quantity;
        this.status = status;
    }

    public Reservation(){

    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "qty", nullable = false)
    private Integer quantity;

    @Column(name="status", nullable = false)
    @Enumerated(EnumType.STRING)
    private ReservationStatus status = ReservationStatus.RESERVED;


}
