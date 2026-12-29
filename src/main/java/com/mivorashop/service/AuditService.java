package com.mivorashop.service;

import com.mivorashop.AppUser;
import com.mivorashop.entity.AuditLog;
import com.mivorashop.repository.AuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final AuditLogRepository auditLogs;

    public AuditService(AuditLogRepository auditLogs) {
        this.auditLogs = auditLogs;
    }

    public void log(AppUser actor, String action, String entityType, Object entityId, String details, HttpServletRequest request) {
        try {
            AuditLog entry = new AuditLog();
            if (actor != null) {
                entry.actorId = actor.id;
                entry.actorEmail = actor.email;
                entry.actorRole = actor.role;
            }
            entry.action = action;
            entry.entityType = entityType;
            entry.entityId = entityId == null ? null : String.valueOf(entityId);
            entry.details = details == null ? null : (details.length() > 1950 ? details.substring(0, 1950) : details);
            entry.ipAddress = extractIp(request);
            auditLogs.save(entry);
        } catch (Exception ignored) {
            // Audit logging must not break primary business transactions.
        }
    }

    public void log(AppUser actor, String action, String entityType, Object entityId, String details) {
        log(actor, action, entityType, entityId, details, null);
    }

    private String extractIp(HttpServletRequest request) {
        if (request == null) return null;
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
