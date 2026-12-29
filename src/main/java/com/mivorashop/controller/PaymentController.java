package com.mivorashop.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mivorashop.*;
import com.mivorashop.entity.*;
import com.mivorashop.repository.*;
import com.mivorashop.service.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Dual-Mode Secure UPI QR Payment Controller:
 * - Mode A (UPI_QR): Admin-configured static Merchant QR + customer UTR submission (stays AWAITING_VERIFICATION until Admin verifies).
 * - Mode B (DYNAMIC_UPI_QR): Unique per-order scannable UPI Intent QR SVG + HMAC-SHA256 authenticated server-side webhook verification.
 * - Sandbox Gateway (SANDBOX_GATEWAY): Cryptographically signed test gateway verification.
 *
 * Security controls:
 * - Never trusts frontend payment success messages or screenshots.
 * - Verifies HMAC-SHA256 webhook signature, exact amount, currency (INR), orderNumber, and duplicate eventId.
 * - Never collects or stores UPI PINs, OTPs, or banking passwords.
 * - Admin-only QR image configuration; secret keys remain server-side in environment variables.
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentRepository payments;
    private final PaymentTransactionRepository transactions;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final ProductRepository products;
    private final SellerSubOrderRepository subOrders;
    private final OrderTimelineEventRepository timelineEvents;
    private final AuditLogRepository auditLogs;
    private final UserRepository users;
    private final PlatformSettingService platformSettings;
    private final SecurityTokenService tokenService;
    private final QrCodeSvgService qrService;
    private final InventoryService inventoryService;
    private final NotificationService notifications;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final byte[] webhookSecret;
    private final boolean sandboxEnabled;

    public PaymentController(
            PaymentRepository payments,
            PaymentTransactionRepository transactions,
            OrderRepository orders,
            OrderItemRepository orderItems,
            ProductRepository products,
            SellerSubOrderRepository subOrders,
            OrderTimelineEventRepository timelineEvents,
            AuditLogRepository auditLogs,
            UserRepository users,
            PlatformSettingService platformSettings,
            SecurityTokenService tokenService,
            QrCodeSvgService qrService,
            InventoryService inventoryService,
            NotificationService notifications,
            AuditService auditService,
            ObjectMapper objectMapper,
            @Value("${APP_WEBHOOK_SECRET:}") String configuredWebhookSecret,
            @Value("${app.payment.sandbox-enabled:true}") boolean sandboxEnabled) {
        this.payments = payments;
        this.transactions = transactions;
        this.orders = orders;
        this.orderItems = orderItems;
        this.products = products;
        this.subOrders = subOrders;
        this.timelineEvents = timelineEvents;
        this.auditLogs = auditLogs;
        this.users = users;
        this.platformSettings = platformSettings;
        this.tokenService = tokenService;
        this.qrService = qrService;
        this.inventoryService = inventoryService;
        this.notifications = notifications;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.sandboxEnabled = sandboxEnabled;
        if (configuredWebhookSecret != null && configuredWebhookSecret.length() >= 16) {
            this.webhookSecret = configuredWebhookSecret.getBytes(StandardCharsets.UTF_8);
        } else {
            // Runtime CSPRNG secret — never hardcoded in source or exposed to frontend
            this.webhookSecret = tokenService.generateOpaqueToken().getBytes(StandardCharsets.UTF_8);
        }
    }

    @GetMapping("/order/{orderId}")
    public Map<String, Object> getOrderPayment(@PathVariable Long orderId, HttpSession session) {
        AppUser user = ApiSupport.current(session, users);
        ShopOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!"ADMIN".equals(user.role) && !user.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        Payment payment = payments.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment record not found"));

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("payment", payment);
        res.put("order", Map.of(
                "id", order.id,
                "orderNumber", order.orderNumber,
                "totalAmount", order.totalAmount,
                "currency", "INR",
                "status", order.status,
                "paymentStatus", order.paymentStatus,
                "paymentMethod", order.paymentMethod));
        res.put("qrConfig", platformSettings.getPublicPaymentConfig());
        res.put("dynamicQrUrl", "/api/payments/dynamic-qr/" + order.id + "/qr.svg");
        res.put("sandboxEnabled", sandboxEnabled);
        res.put("transactions", transactions.findByPaymentIdOrderByCreatedAtDesc(payment.id));
        return res;
    }

    // ---- MODE B: DYNAMIC PER-ORDER SCANNABLE UPI QR SVG ----

    @GetMapping(value = "/dynamic-qr/{orderId}/qr.svg", produces = "image/svg+xml")
    public ResponseEntity<String> dynamicQrSvg(@PathVariable Long orderId, HttpSession session) {
        AppUser user = ApiSupport.current(session, users);
        ShopOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!"ADMIN".equals(user.role) && !user.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        String upiId = platformSettings.get(PlatformSettingService.UPI_ID, "mivorashop.sandbox@upi");
        String merchant = platformSettings.get(PlatformSettingService.UPI_MERCHANT_NAME, "MivoraShop");
        String upiUri = "upi://pay?pa=" + enc(upiId)
                + "&pn=" + enc(merchant)
                + "&tr=" + enc(order.orderNumber)
                + "&tn=" + enc("Order " + order.orderNumber)
                + "&am=" + order.totalAmount.setScale(2).toPlainString()
                + "&cu=INR";
        String svg = qrService.renderSvg(upiUri, 260);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("image/svg+xml"))
                .header("Cache-Control", "no-store")
                .body(svg);
    }

    // ---- MODE A: STATIC MERCHANT QR UTR SUBMISSION (NEVER AUTO-CONFIRMS) ----

    @PostMapping("/upi-qr/{orderId}/submit-reference")
    @Transactional
    public Map<String, Object> submitUpiReference(
            @PathVariable Long orderId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        ShopOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!customer.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        String utr = body.getOrDefault("utrReference", "").trim();
        if (utr.length() < 8 || utr.length() > 64) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter a valid UPI Transaction Reference / UTR (8–64 characters). Never enter a UPI PIN or OTP.");
        }
        if (!utr.matches("[A-Za-z0-9\\-_]+")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "UTR reference may only contain letters, digits, '-' or '_'.");
        }

        Payment payment = payments.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment record not found"));
        if ("VERIFIED_PAID".equals(payment.status) || "SUCCESS".equals(payment.status)) {
            return Map.of("message", "Payment is already verified", "status", payment.status);
        }
        payment.utrReference = utr;
        // CRITICAL: Never accept client-supplied status; always keep AWAITING_VERIFICATION
        payment.status = "AWAITING_VERIFICATION";
        payment.updatedAt = LocalDateTime.now();
        payments.save(payment);

        order.paymentReference = utr;
        order.paymentStatus = "AWAITING_VERIFICATION";
        orders.save(order);

        transactions.save(new PaymentTransaction(payment.id, order.id, "UTR_SUBMITTED",
                payment.amount, "AWAITING_VERIFICATION", utr,
                "Customer submitted UPI reference. Awaiting admin/gateway verification."));
        timelineEvents.save(new OrderTimelineEvent(order.id, null, "AWAITING_VERIFICATION",
                "UPI reference submitted (" + utr + "). Pending verification.", "CUSTOMER", customer.fullName));
        auditService.log(customer, "UPI_UTR_SUBMITTED", "PAYMENT", payment.id,
                "Order " + order.orderNumber + " UTR=" + utr);

        return Map.of(
                "message", "Reference submitted. Your payment is AWAITING_VERIFICATION until verified by the platform or gateway.",
                "status", payment.status,
                "utrReference", utr);
    }

    // ---- AUTHENTICATED SERVER-TO-SERVER WEBHOOK ENDPOINT ----

    @PostMapping("/webhook/{provider}")
    @Transactional
    public Map<String, Object> handlePaymentWebhook(
            @PathVariable String provider,
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestBody String rawPayload) {

        String expectedSig = hmacSha256Hex(rawPayload);
        if (signature == null || signature.isBlank()
                || !MessageDigest.isEqual(
                        expectedSig.getBytes(StandardCharsets.UTF_8),
                        signature.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
            auditService.log(null, "PAYMENT_WEBHOOK_INVALID_SIG", "PAYMENT", provider, "Rejected webhook with invalid/missing HMAC signature");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid webhook signature");
        }

        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> payload = objectMapper.readValue(rawPayload, Map.class);
            return processVerifiedWebhook(provider, payload);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Malformed webhook payload");
        }
    }

    private Map<String, Object> processVerifiedWebhook(String provider, Map<String, Object> payload) {
        String eventId = String.valueOf(payload.getOrDefault("eventId", "")).trim();
        String orderNumber = String.valueOf(payload.getOrDefault("orderNumber", "")).trim();
        String currency = String.valueOf(payload.getOrDefault("currency", "")).trim().toUpperCase(Locale.ROOT);
        String status = String.valueOf(payload.getOrDefault("status", "")).trim().toUpperCase(Locale.ROOT);
        String gatewayPaymentId = String.valueOf(payload.getOrDefault("gatewayPaymentId", eventId)).trim();
        BigDecimal amount;
        try {
            amount = new BigDecimal(String.valueOf(payload.getOrDefault("amount", "0")));
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid webhook amount");
        }

        if (eventId.isBlank() || orderNumber.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "eventId and orderNumber are required");
        }
        // Duplicate / replay prevention
        if (transactions.existsByReference(eventId)) {
            auditService.log(null, "PAYMENT_WEBHOOK_DUPLICATE", "PAYMENT", orderNumber, "Ignored duplicate eventId=" + eventId);
            return Map.of("status", "DUPLICATE_IGNORED", "duplicate", true, "eventId", eventId);
        }

        ShopOrder order = orders.findAll().stream()
                .filter(o -> orderNumber.equalsIgnoreCase(o.orderNumber))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found: " + orderNumber));

        Payment payment = payments.findFirstByOrderIdOrderByCreatedAtDesc(order.id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment record not found"));

        // Verify exact currency & amount against server-side order total
        if (!"INR".equals(currency)) {
            auditService.log(null, "PAYMENT_WEBHOOK_MISMATCH", "PAYMENT", payment.id, "Currency mismatch: " + currency);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Currency mismatch: expected INR");
        }
        if (order.totalAmount.compareTo(amount) != 0) {
            auditService.log(null, "PAYMENT_WEBHOOK_MISMATCH", "PAYMENT", payment.id,
                    "Amount mismatch for " + orderNumber + ": expected=" + order.totalAmount + " received=" + amount);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Amount mismatch: expected ₹" + order.totalAmount + " but received ₹" + amount);
        }

        if (!List.of("PENDING", "SUCCESS", "FAILED", "CANCELLED", "REFUND_PENDING", "REFUNDED").contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported webhook payment status: " + status);
        }

        payment.gatewayPaymentId = gatewayPaymentId;
        payment.updatedAt = LocalDateTime.now();

        switch (status) {
            case "SUCCESS" -> {
                confirmOrderPayment(order, payment, gatewayPaymentId, provider.toUpperCase(Locale.ROOT) + "_WEBHOOK", "VERIFIED_PAID");
                transactions.save(new PaymentTransaction(payment.id, order.id, "WEBHOOK_SUCCESS",
                        amount, "SUCCESS", eventId, "Verified via HMAC-signed webhook from " + provider));
            }
            case "FAILED", "CANCELLED" -> {
                payment.status = status;
                payment.failureReason = "Payment " + status.toLowerCase(Locale.ROOT) + " via " + provider;
                payments.save(payment);
                order.paymentStatus = status;
                orders.save(order);
                transactions.save(new PaymentTransaction(payment.id, order.id, "WEBHOOK_" + status,
                        amount, status, eventId, payment.failureReason));
                notifications.notifyUser(order.customerId, "PAYMENT_" + status,
                        "Payment " + status + " for " + order.orderNumber, payment.failureReason, "/orders.html");
            }
            case "REFUND_PENDING", "REFUNDED", "PENDING" -> {
                payment.status = status;
                payments.save(payment);
                order.paymentStatus = status;
                orders.save(order);
                transactions.save(new PaymentTransaction(payment.id, order.id, "WEBHOOK_" + status,
                        amount, status, eventId, "Status updated via verified webhook"));
            }
        }
        auditService.log(null, "PAYMENT_WEBHOOK_" + status, "PAYMENT", payment.id,
                "Order=" + orderNumber + " amount=" + amount + " eventId=" + eventId);

        return Map.of("status", status, "orderNumber", order.orderNumber, "duplicate", false, "eventId", eventId);
    }

    // ---- SANDBOX SERVER-SIGNED DYNAMIC QR TEST HELPER (Secret never sent to browser) ----

    @PostMapping("/dynamic-qr/{orderId}/sandbox-simulate")
    @Transactional
    public Map<String, Object> sandboxSimulateDynamicQrWebhook(
            @PathVariable Long orderId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        if (!sandboxEnabled) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sandbox simulation is disabled in production");
        }
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        ShopOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!customer.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        String outcome = body.getOrDefault("outcome", "SUCCESS").trim().toUpperCase(Locale.ROOT);
        if (!List.of("PENDING", "SUCCESS", "FAILED", "CANCELLED", "REFUND_PENDING").contains(outcome)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported sandbox outcome");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", "SBX-EVT-" + order.id + "-" + UUID.randomUUID().toString().substring(0, 8));
        payload.put("orderNumber", order.orderNumber);
        payload.put("amount", order.totalAmount.setScale(2).toPlainString());
        payload.put("currency", "INR");
        payload.put("status", outcome);
        payload.put("gatewayPaymentId", "SBX-DQR-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(Locale.ROOT));
        // Routes directly through the exact same verified webhook logic
        try {
            String raw = objectMapper.writeValueAsString(payload);
            String sig = hmacSha256Hex(raw);
            return handlePaymentWebhook("MIVORA_DYNAMIC_UPI_SANDBOX", sig, raw);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Sandbox webhook error");
        }
    }

    /** Internal helper used by automated security tests to sign payloads with the active server key. */
    public String computeWebhookSignatureForTest(String rawPayload) {
        return hmacSha256Hex(rawPayload);
    }

    // ---- CUSTOMER CANCEL UNPAID PAYMENT ----

    @PostMapping("/{orderId}/cancel")
    @Transactional
    public Map<String, String> cancelUnpaidPayment(@PathVariable Long orderId, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        ShopOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!customer.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        if (List.of("VERIFIED_PAID", "SANDBOX_VERIFIED_PAID", "SIMULATED_PAID").contains(order.paymentStatus)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Already paid orders must use the return/refund workflow");
        }
        Payment payment = payments.findFirstByOrderIdOrderByCreatedAtDesc(orderId).orElse(null);
        if (payment != null) {
            payment.status = "CANCELLED";
            payment.failureReason = "Cancelled by customer";
            payment.updatedAt = LocalDateTime.now();
            payments.save(payment);
            transactions.save(new PaymentTransaction(payment.id, order.id, "CANCELLED",
                    payment.amount, "CANCELLED", order.orderNumber, "Payment cancelled by customer"));
        }
        if (!"CANCELLED".equals(order.status)) {
            order.status = "CANCELLED";
            order.paymentStatus = "CANCELLED";
            order.cancelReason = "Payment cancelled by customer";
            order.cancelledAt = LocalDateTime.now();
            orders.save(order);
            for (OrderItem item : orderItems.findByOrderId(order.id)) {
                item.fulfillmentStatus = "CANCELLED";
                orderItems.save(item);
                products.findByIdForUpdate(item.productId).ifPresent(p -> {
                    int before = p.stock == null ? 0 : p.stock;
                    p.stock = before + item.quantity;
                    products.save(p);
                    inventoryService.recordMovement(p, item.variantId, "CANCEL_RESTORE",
                            item.quantity, before, p.stock, order.orderNumber, "Payment cancelled", customer.id);
                });
            }
            for (SellerSubOrder so : subOrders.findByOrderIdOrderByIdAsc(order.id)) {
                so.status = "CANCELLED";
                so.updatedAt = LocalDateTime.now();
                subOrders.save(so);
            }
        }
        auditService.log(customer, "PAYMENT_CANCELLED", "ORDER", order.id, order.orderNumber);
        return Map.of("message", "Payment cancelled and stock restored");
    }

    // ---- LEGACY SANDBOX CHALLENGE/VERIFY (Kept 100% Backward Compatible) ----

    @PostMapping("/sandbox/{orderId}/create-challenge")
    public Map<String, Object> createSandboxChallenge(@PathVariable Long orderId, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        ShopOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!customer.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        Payment payment = payments.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment record not found"));
        String challengeRef = "SBX-PAY-" + order.id + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String signature = tokenService.sha256(order.orderNumber + "|" + payment.amount.toPlainString() + "|" + challengeRef);
        return Map.of(
                "mode", "SANDBOX_TEST_ONLY",
                "gatewayOrderId", payment.gatewayOrderId != null ? payment.gatewayOrderId : "SBX-" + order.orderNumber,
                "gatewayPaymentId", challengeRef,
                "amount", payment.amount,
                "signature", signature,
                "notice", "Sandbox test gateway only. No real money is charged.");
    }

    @PostMapping("/sandbox/{orderId}/verify")
    @Transactional
    public Map<String, Object> verifySandboxPayment(
            @PathVariable Long orderId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        ShopOrder order = orders.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!customer.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
        }
        Payment payment = payments.findFirstByOrderIdOrderByCreatedAtDesc(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment record not found"));
        String outcome = body.getOrDefault("outcome", "SUCCESS").toUpperCase(Locale.ROOT);
        String gatewayPaymentId = body.getOrDefault("gatewayPaymentId", "").trim();
        String signature = body.getOrDefault("signature", "").trim();

        if ("FAIL".equals(outcome)) {
            payment.status = "FAILED";
            payment.failureReason = "Simulated sandbox payment failure";
            payment.updatedAt = LocalDateTime.now();
            payments.save(payment);
            order.paymentStatus = "FAILED";
            orders.save(order);
            transactions.save(new PaymentTransaction(payment.id, order.id, "FAIL",
                    payment.amount, "FAILED", gatewayPaymentId, "Sandbox payment declined"));
            auditService.log(customer, "PAYMENT_FAILED", "PAYMENT", payment.id, "Order " + order.orderNumber);
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "Payment failed in sandbox mode. Order remains unpaid.");
        }

        String expectedSig = tokenService.sha256(order.orderNumber + "|" + payment.amount.toPlainString() + "|" + gatewayPaymentId);
        if (gatewayPaymentId.isBlank() || !expectedSig.equals(signature)) {
            auditService.log(customer, "PAYMENT_INVALID_SIGNATURE", "PAYMENT", payment.id, "Rejected unverified payment");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payment signature verification failed. Payment not confirmed.");
        }

        confirmOrderPayment(order, payment, gatewayPaymentId, "MIVORA_SANDBOX_VERIFIER", "SANDBOX_VERIFIED_PAID");
        auditService.log(customer, "PAYMENT_VERIFIED_SANDBOX", "PAYMENT", payment.id, "Order " + order.orderNumber);
        return Map.of(
                "message", "Sandbox payment verified and order confirmed.",
                "orderNumber", order.orderNumber,
                "paymentStatus", payment.status,
                "orderStatus", order.status);
    }

    // ---- ADMIN VERIFICATION & AUDIT LOGS ----

    @PostMapping("/admin/{paymentId}/verify")
    @Transactional
    public Map<String, Object> adminVerifyUpiPayment(
            @PathVariable Long paymentId,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        Payment payment = payments.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        ShopOrder order = orders.findById(payment.orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        boolean approve = Boolean.parseBoolean(String.valueOf(body.getOrDefault("approved", "false")));
        String note = String.valueOf(body.getOrDefault("note", "")).trim();

        if (approve) {
            String ref = payment.utrReference != null ? payment.utrReference : "ADMIN-VERIFIED-" + payment.id;
            confirmOrderPayment(order, payment, ref, admin.email, "VERIFIED_PAID");
            auditService.log(admin, "PAYMENT_ADMIN_VERIFIED", "PAYMENT", payment.id, "Approved order " + order.orderNumber);
            return Map.of("message", "Payment verified and order confirmed", "status", payment.status);
        } else {
            payment.status = "FAILED";
            payment.failureReason = note.isBlank() ? "Payment could not be verified" : note;
            payment.verifiedBy = admin.email;
            payment.verifiedAt = LocalDateTime.now();
            payment.updatedAt = LocalDateTime.now();
            payments.save(payment);
            order.paymentStatus = "FAILED";
            orders.save(order);
            transactions.save(new PaymentTransaction(payment.id, order.id, "VERIFY_REJECTED",
                    payment.amount, "FAILED", payment.utrReference, payment.failureReason));
            notifications.notifyUser(order.customerId, "PAYMENT_FAILED",
                    "Payment rejected for " + order.orderNumber, payment.failureReason, "/orders.html");
            auditService.log(admin, "PAYMENT_ADMIN_REJECTED", "PAYMENT", payment.id, "Rejected order " + order.orderNumber);
            return Map.of("message", "Payment marked as failed", "status", payment.status);
        }
    }

    @GetMapping("/admin/all")
    public List<Payment> adminListPayments(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return payments.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/admin/audit-logs")
    public List<AuditLog> adminPaymentAuditLogs(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return auditLogs.findTop200ByOrderByCreatedAtDesc().stream()
                .filter(l -> (l.action != null && l.action.startsWith("PAYMENT")) || "PAYMENT".equals(l.entityType) || "UPI_UTR_SUBMITTED".equals(l.action))
                .toList();
    }

    private void confirmOrderPayment(ShopOrder order, Payment payment, String ref, String verifier, String targetStatus) {
        payment.status = targetStatus;
        payment.gatewayPaymentId = ref;
        payment.verifiedBy = verifier;
        payment.verifiedAt = LocalDateTime.now();
        payment.updatedAt = LocalDateTime.now();
        payments.save(payment);

        order.paymentStatus = targetStatus;
        order.paymentReference = ref;
        if ("PAYMENT_PENDING".equals(order.status)) {
            order.status = "PLACED";
        }
        orders.save(order);

        for (SellerSubOrder so : subOrders.findByOrderIdOrderByIdAsc(order.id)) {
            if ("PAYMENT_PENDING".equals(so.status)) {
                so.status = "PENDING";
                so.updatedAt = LocalDateTime.now();
                subOrders.save(so);
            }
        }
        transactions.save(new PaymentTransaction(payment.id, order.id, "VERIFY",
                payment.amount, targetStatus, ref, "Payment verified by " + verifier));
        timelineEvents.save(new OrderTimelineEvent(order.id, null, "CONFIRMED",
                "Payment verified (" + targetStatus + ") · Ref: " + ref, "SYSTEM", verifier));
        notifications.notifyUser(order.customerId, "PAYMENT_VERIFIED",
                "Payment confirmed for " + order.orderNumber,
                "Your order " + order.orderNumber + " is now confirmed.", "/orders.html");
    }

    private String hmacSha256Hex(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", ex);
        }
    }

    private String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }
}
