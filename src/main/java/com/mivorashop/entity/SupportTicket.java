package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "support_tickets", indexes = {
    @Index(name = "idx_ticket_user", columnList = "userId"),
    @Index(name = "idx_ticket_status", columnList = "status")
})
public class SupportTicket {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(unique = true, length = 40)
    public String ticketNumber;

    @Column(nullable = false)
    public Long userId;

    @Column(length = 20)
    public String userRole;

    public Long orderId;

    public Long sellerId;

    @Column(length = 60)
    public String category = "GENERAL";

    @Column(nullable = false, length = 200)
    public String subject;

    @Column(nullable = false, length = 2000)
    public String message;

    @Column(nullable = false, length = 30)
    public String status = "OPEN";

    @Column(length = 2000)
    public String adminResponse;

    public LocalDateTime createdAt = LocalDateTime.now();

    public LocalDateTime updatedAt = LocalDateTime.now();

    public SupportTicket() {}
}
