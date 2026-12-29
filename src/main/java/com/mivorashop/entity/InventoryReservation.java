package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "inventory_reservations", indexes = {
    @Index(name = "idx_inv_res_product", columnList = "productId"),
    @Index(name = "idx_inv_res_order", columnList = "orderId")
})
public class InventoryReservation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long productId;

    public Long variantId;

    @Column(nullable = false)
    public Long customerId;

    public Long orderId;

    @Column(nullable = false)
    public Integer quantity;

    @Column(nullable = false, length = 20)
    public String status = "ACTIVE";

    public LocalDateTime expiresAt;

    public LocalDateTime createdAt = LocalDateTime.now();

    public InventoryReservation() {}
}
