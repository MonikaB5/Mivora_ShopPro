package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "order_timeline_events", indexes = {
    @Index(name = "idx_timeline_order", columnList = "orderId")
})
public class OrderTimelineEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long orderId;

    public Long subOrderId;

    @Column(nullable = false, length = 40)
    public String status;

    @Column(length = 500)
    public String note;

    @Column(length = 20)
    public String actorRole;

    @Column(length = 120)
    public String actorName;

    public LocalDateTime createdAt = LocalDateTime.now();

    public OrderTimelineEvent() {}

    public OrderTimelineEvent(Long orderId, Long subOrderId, String status, String note, String actorRole, String actorName) {
        this.orderId = orderId;
        this.subOrderId = subOrderId;
        this.status = status;
        this.note = note;
        this.actorRole = actorRole;
        this.actorName = actorName;
    }
}
