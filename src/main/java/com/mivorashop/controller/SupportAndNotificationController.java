package com.mivorashop.controller;

import com.mivorashop.*;
import com.mivorashop.entity.Notification;
import com.mivorashop.entity.SupportTicket;
import com.mivorashop.repository.NotificationRepository;
import com.mivorashop.repository.SupportTicketRepository;
import com.mivorashop.service.AuditService;
import com.mivorashop.service.NotificationService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class SupportAndNotificationController {

    private final NotificationRepository notifications;
    private final SupportTicketRepository tickets;
    private final UserRepository users;
    private final NotificationService notificationService;
    private final AuditService auditService;

    public SupportAndNotificationController(
            NotificationRepository notifications,
            SupportTicketRepository tickets,
            UserRepository users,
            NotificationService notificationService,
            AuditService auditService) {
        this.notifications = notifications;
        this.tickets = tickets;
        this.users = users;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    // ---- NOTIFICATION CENTER ----

    @GetMapping("/notifications")
    public List<Notification> myNotifications(HttpSession session) {
        AppUser user = ApiSupport.current(session, users);
        return notifications.findByUserIdOrderByCreatedAtDesc(user.id);
    }

    @GetMapping("/notifications/unread-count")
    public Map<String, Long> unreadCount(HttpSession session) {
        AppUser user = ApiSupport.current(session, users);
        return Map.of("unread", notifications.countByUserIdAndIsReadFalse(user.id));
    }

    @PostMapping("/notifications/{id}/read")
    public Map<String, String> markRead(@PathVariable Long id, HttpSession session) {
        AppUser user = ApiSupport.current(session, users);
        Notification n = notifications.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Notification not found"));
        if (!user.id.equals(n.userId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        n.isRead = true;
        notifications.save(n);
        return Map.of("message", "Marked as read");
    }

    @PostMapping("/notifications/read-all")
    public Map<String, String> markAllRead(HttpSession session) {
        AppUser user = ApiSupport.current(session, users);
        List<Notification> list = notifications.findByUserIdOrderByCreatedAtDesc(user.id);
        for (Notification n : list) {
            if (!Boolean.TRUE.equals(n.isRead)) {
                n.isRead = true;
                notifications.save(n);
            }
        }
        return Map.of("message", "All notifications marked as read");
    }

    // ---- SUPPORT TICKETS & COMPLAINTS ----

    @PostMapping("/support/tickets")
    @ResponseStatus(HttpStatus.CREATED)
    public SupportTicket createTicket(@RequestBody Map<String, Object> body, HttpSession session) {
        AppUser user = ApiSupport.current(session, users);
        String subject = String.valueOf(body.getOrDefault("subject", "")).trim();
        String message = String.valueOf(body.getOrDefault("message", "")).trim();
        if (subject.isBlank() || message.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Subject and message are required");
        }
        SupportTicket t = new SupportTicket();
        t.userId = user.id;
        t.userRole = user.role;
        t.category = String.valueOf(body.getOrDefault("category", "GENERAL")).toUpperCase(Locale.ROOT);
        t.subject = subject;
        t.message = message;
        if (body.get("orderId") != null && !String.valueOf(body.get("orderId")).isBlank()) {
            t.orderId = Long.valueOf(String.valueOf(body.get("orderId")));
        }
        if (body.get("sellerId") != null && !String.valueOf(body.get("sellerId")).isBlank()) {
            t.sellerId = Long.valueOf(String.valueOf(body.get("sellerId")));
        }
        t = tickets.save(t);
        t.ticketNumber = "TKT-" + String.format("%06d", t.id);
        t = tickets.save(t);
        auditService.log(user, "SUPPORT_TICKET_CREATED", "TICKET", t.id, t.ticketNumber + ": " + subject);
        return t;
    }

    @GetMapping("/support/my-tickets")
    public List<SupportTicket> myTickets(HttpSession session) {
        AppUser user = ApiSupport.current(session, users);
        return tickets.findByUserIdOrderByCreatedAtDesc(user.id);
    }

    @GetMapping("/admin/tickets")
    public List<SupportTicket> adminTickets(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return tickets.findAllByOrderByCreatedAtDesc();
    }

    @PutMapping("/admin/tickets/{id}")
    public SupportTicket updateTicket(@PathVariable Long id, @RequestBody Map<String, String> body, HttpSession session) {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        SupportTicket t = tickets.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Ticket not found"));
        String status = body.getOrDefault("status", t.status).toUpperCase(Locale.ROOT);
        if (!List.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED").contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid ticket status");
        }
        t.status = status;
        if (body.containsKey("adminResponse")) t.adminResponse = body.get("adminResponse").trim();
        t.updatedAt = LocalDateTime.now();
        t = tickets.save(t);
        notificationService.notifyUser(t.userId, "SUPPORT_REPLY",
                "Update on ticket " + t.ticketNumber,
                "Status: " + status + (t.adminResponse != null ? " — " + t.adminResponse : ""),
                "/support.html");
        auditService.log(admin, "SUPPORT_TICKET_UPDATED", "TICKET", t.id, t.ticketNumber + " -> " + status);
        return t;
    }

    @GetMapping("/seller/tickets")
    public List<SupportTicket> sellerTickets(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        return tickets.findBySellerIdOrderByCreatedAtDesc(seller.id);
    }
}
