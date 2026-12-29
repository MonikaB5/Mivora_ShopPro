package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "notifications", indexes = {
    @Index(name = "idx_notif_user", columnList = "userId")
})
public class Notification {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(nullable = false)
    public Long userId;

    @Column(nullable = false, length = 40)
    public String type;

    @Column(nullable = false, length = 180)
    public String title;

    @Column(nullable = false, length = 1000)
    public String message;

    @Column(length = 300)
    public String linkUrl;

    public Boolean isRead = false;

    public LocalDateTime createdAt = LocalDateTime.now();

    public Notification() {}

    public Notification(Long userId, String type, String title, String message, String linkUrl) {
        this.userId = userId;
        this.type = type;
        this.title = title;
        this.message = message;
        this.linkUrl = linkUrl;
    }
}
