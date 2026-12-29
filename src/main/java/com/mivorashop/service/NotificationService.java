package com.mivorashop.service;

import com.mivorashop.entity.Notification;
import com.mivorashop.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public void notifyUser(Long userId, String type, String title, String message, String linkUrl) {
        if (userId == null) return;
        try {
            Notification n = new Notification(userId, type, title, message, linkUrl);
            notifications.save(n);
            // Structured email outbox log (real SMTP relay requires spring.mail credentials in production)
            log.info("[NOTIFICATION_OUTBOX] userId={} type={} title={}", userId, type, title);
        } catch (Exception ignored) {
            // Non-blocking notification persistence
        }
    }
}
