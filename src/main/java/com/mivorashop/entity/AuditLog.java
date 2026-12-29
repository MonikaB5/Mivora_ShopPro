package com.mivorashop.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "audit_logs", indexes = {
    @Index(name = "idx_audit_actor", columnList = "actorId"),
    @Index(name = "idx_audit_created", columnList = "createdAt")
})
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public Long actorId;

    @Column(length = 150)
    public String actorEmail;

    @Column(length = 20)
    public String actorRole;

    @Column(nullable = false, length = 80)
    public String action;

    @Column(length = 60)
    public String entityType;

    @Column(length = 60)
    public String entityId;

    @Column(length = 2000)
    public String details;

    @Column(length = 64)
    public String ipAddress;

    public LocalDateTime createdAt = LocalDateTime.now();

    public AuditLog() {}
}
