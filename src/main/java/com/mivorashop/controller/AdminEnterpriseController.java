package com.mivorashop.controller;

import com.mivorashop.*;
import com.mivorashop.entity.*;
import com.mivorashop.repository.*;
import com.mivorashop.service.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
public class AdminEnterpriseController {

    private final UserRepository users;
    private final SellerProfileRepository sellerProfiles;
    private final ProductRepository products;
    private final CategoryRepository categories;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final SellerSubOrderRepository subOrders;
    private final PaymentRepository payments;
    private final PaymentTransactionRepository paymentTransactions;
    private final CouponRepository coupons;
    private final ReturnRequestRepository returnRequests;
    private final RefundRepository refunds;
    private final SellerPayoutRepository payouts;
    private final AuditLogRepository auditLogs;
    private final PlatformSettingService platformSettings;
    private final CommissionPolicy commissionPolicy;
    private final InventoryService inventoryService;
    private final NotificationService notifications;
    private final AuditService auditService;
    private final CsvExportService csvExportService;
    private final Path uploadDirectory;

    public AdminEnterpriseController(
            UserRepository users,
            SellerProfileRepository sellerProfiles,
            ProductRepository products,
            CategoryRepository categories,
            OrderRepository orders,
            OrderItemRepository orderItems,
            SellerSubOrderRepository subOrders,
            PaymentRepository payments,
            PaymentTransactionRepository paymentTransactions,
            CouponRepository coupons,
            ReturnRequestRepository returnRequests,
            RefundRepository refunds,
            SellerPayoutRepository payouts,
            AuditLogRepository auditLogs,
            PlatformSettingService platformSettings,
            CommissionPolicy commissionPolicy,
            InventoryService inventoryService,
            NotificationService notifications,
            AuditService auditService,
            CsvExportService csvExportService,
            @Value("${app.upload-dir:uploads}") String uploadDirectory) {
        this.users = users;
        this.sellerProfiles = sellerProfiles;
        this.products = products;
        this.categories = categories;
        this.orders = orders;
        this.orderItems = orderItems;
        this.subOrders = subOrders;
        this.payments = payments;
        this.paymentTransactions = paymentTransactions;
        this.coupons = coupons;
        this.returnRequests = returnRequests;
        this.refunds = refunds;
        this.payouts = payouts;
        this.auditLogs = auditLogs;
        this.platformSettings = platformSettings;
        this.commissionPolicy = commissionPolicy;
        this.inventoryService = inventoryService;
        this.notifications = notifications;
        this.auditService = auditService;
        this.csvExportService = csvExportService;
        this.uploadDirectory = Path.of(uploadDirectory).toAbsolutePath().normalize();
    }

    // ---- FINANCIAL OVERVIEW (Gross vs Refunds vs Commission vs Seller Earnings vs Net) ----

    @GetMapping("/overview")
    public Map<String, Object> financialOverview(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        List<ShopOrder> allOrders = orders.findAll();
        List<ShopOrder> activeOrders = allOrders.stream().filter(o -> !"CANCELLED".equals(o.status)).toList();
        long completedOrders = allOrders.stream().filter(o -> "DELIVERED".equals(o.status)).count();
        long cancelledOrders = allOrders.stream().filter(o -> "CANCELLED".equals(o.status)).count();

        BigDecimal grossSales = activeOrders.stream().map(o -> nz(o.totalAmount)).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalRefunds = refunds.findAll().stream()
                .filter(r -> "PROCESSED".equals(r.status))
                .map(r -> nz(r.amount)).reduce(BigDecimal.ZERO, BigDecimal::add);

        Set<Long> cancelledIds = allOrders.stream().filter(o -> "CANCELLED".equals(o.status)).map(o -> o.id).collect(Collectors.toSet());
        BigDecimal totalCommission = orderItems.findAll().stream()
                .filter(i -> !cancelledIds.contains(i.orderId))
                .map(i -> nz(i.commissionAmount)).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalSellerEarnings = grossSales.subtract(totalCommission).subtract(totalRefunds).max(BigDecimal.ZERO);
        BigDecimal totalPayouts = payouts.findAll().stream().map(p -> nz(p.amount)).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pendingPaymentVerifications = BigDecimal.valueOf(payments.findByStatusOrderByCreatedAtDesc("AWAITING_VERIFICATION").size());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalCustomers", users.countByRole("CUSTOMER"));
        out.put("activeCustomers", users.countByRoleAndStatus("CUSTOMER", "ACTIVE"));
        out.put("totalSellers", users.countByRole("SELLER"));
        out.put("approvedSellers", users.countByRoleAndStatus("SELLER", "APPROVED"));
        out.put("pendingSellers", users.countByRoleAndStatus("SELLER", "PENDING"));
        out.put("totalProducts", products.count());
        out.put("pendingModerationProducts", products.findAll().stream().filter(p -> "PENDING".equals(p.approvalStatus)).count());
        out.put("totalOrders", allOrders.size());
        out.put("completedOrders", completedOrders);
        out.put("cancelledOrders", cancelledOrders);
        out.put("grossPlatformSales", grossSales);
        out.put("totalRefunds", totalRefunds);
        out.put("totalCommissions", totalCommission);
        out.put("totalSellerEarnings", totalSellerEarnings);
        out.put("totalPayoutsSent", totalPayouts);
        out.put("netPlatformEarnings", totalCommission); // marketplace fee earned
        out.put("commissionRate", commissionPolicy.rate());
        out.put("pendingPaymentVerifications", pendingPaymentVerifications);
        out.put("openReturns", returnRequests.findAll().stream().filter(r -> "REQUESTED".equals(r.status)).count());
        return out;
    }

    // ---- ENHANCED SELLER MANAGEMENT & COMMISSION OVERRIDE ----

    @GetMapping("/sellers/detailed")
    public List<Map<String, Object>> sellersDetailed(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        List<AppUser> sellerList = users.findByRole("SELLER");
        List<Map<String, Object>> out = new ArrayList<>();
        for (AppUser s : sellerList) {
            SellerProfile sp = sellerProfiles.findByUserId(s.id).orElse(null);
            List<SellerSubOrder> sos = subOrders.findBySellerIdOrderByCreatedAtDesc(s.id).stream()
                    .filter(so -> !"CANCELLED".equals(so.status)).toList();
            BigDecimal sales = sos.stream().map(so -> nz(so.subtotalAmount)).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal comm = sos.stream().map(so -> nz(so.commissionAmount)).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal earn = sos.stream().map(so -> nz(so.sellerEarnings)).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal paid = payouts.findBySellerIdOrderByCreatedAtDesc(s.id).stream()
                    .map(p -> nz(p.amount)).reduce(BigDecimal.ZERO, BigDecimal::add);

            // Compute real performance score: starts at 100, penalize cancellations
            long allSoCount = subOrders.findBySellerIdOrderByCreatedAtDesc(s.id).size();
            long cancelledSoCount = subOrders.findBySellerIdOrderByCreatedAtDesc(s.id).stream()
                    .filter(so -> "CANCELLED".equals(so.status)).count();
            BigDecimal score = allSoCount == 0 ? BigDecimal.valueOf(100)
                    : BigDecimal.valueOf(100 - (cancelledSoCount * 20.0 / allSoCount)).setScale(1, RoundingMode.HALF_UP);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", s.id);
            row.put("fullName", s.fullName);
            row.put("email", s.email);
            row.put("phone", s.phone);
            row.put("shopName", s.shopName);
            row.put("businessName", sp != null && sp.businessName != null ? sp.businessName : s.businessName);
            row.put("city", sp != null && sp.city != null ? sp.city : s.city);
            row.put("state", sp != null && sp.state != null ? sp.state : s.state);
            row.put("status", s.status);
            row.put("commissionRate", sp != null && sp.commissionRateOverride != null ? sp.commissionRateOverride : commissionPolicy.rate());
            row.put("ratingAvg", sp == null ? BigDecimal.ZERO : sp.ratingAvg);
            row.put("performanceScore", score);
            row.put("totalOrders", sos.size());
            row.put("productCount", products.countBySellerId(s.id));
            row.put("totalSales", sales);
            row.put("totalCommission", comm);
            row.put("sellerEarnings", earn);
            row.put("paidOut", paid);
            row.put("balanceDue", earn.subtract(paid).max(BigDecimal.ZERO));
            out.add(row);
        }
        return out;
    }

    @PutMapping("/sellers/{id}/commission")
    public Map<String, Object> setSellerCommission(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        AppUser seller = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Seller not found"));
        if (!"SELLER".equals(seller.role)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Not a seller");
        BigDecimal rate = new BigDecimal(body.getOrDefault("commissionRate", "5"));
        if (rate.compareTo(BigDecimal.ZERO) < 0 || rate.compareTo(new BigDecimal("100")) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Commission rate must be 0–100");
        }
        SellerProfile sp = sellerProfiles.findByUserId(seller.id).orElseGet(() -> {
            SellerProfile c = new SellerProfile();
            c.userId = seller.id;
            c.shopName = seller.shopName;
            c.approvalStatus = seller.status;
            return c;
        });
        sp.commissionRateOverride = rate;
        sp.updatedAt = LocalDateTime.now();
        sellerProfiles.save(sp);
        auditService.log(admin, "SELLER_COMMISSION_UPDATED", "SELLER", seller.id, "Commission override=" + rate + "%");
        return Map.of("message", "Seller commission updated", "commissionRate", rate);
    }

    // ---- PRODUCT MODERATION ----

    @PutMapping("/products/{id}/approval")
    public Map<String, String> moderateProduct(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        Product p = products.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        String status = body.getOrDefault("approvalStatus", "APPROVED").toUpperCase(Locale.ROOT);
        if (!List.of("APPROVED", "PENDING", "REJECTED").contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Status must be APPROVED, PENDING or REJECTED");
        }
        p.approvalStatus = status;
        if ("REJECTED".equals(status)) p.status = "INACTIVE";
        if ("APPROVED".equals(status)) p.status = "ACTIVE";
        products.save(p);
        notifications.notifyUser(p.sellerId, "PRODUCT_MODERATION",
                "Product " + status + ": " + p.name,
                "Admin set approval status to " + status + ".", "/seller.html#products");
        auditService.log(admin, "PRODUCT_MODERATION_" + status, "PRODUCT", p.id, p.name);
        return Map.of("message", "Product approval status updated to " + status);
    }

    // ---- COUPON MANAGEMENT ----

    @GetMapping("/coupons")
    public List<Coupon> listCoupons(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return coupons.findAll();
    }

    @PostMapping("/coupons")
    @ResponseStatus(HttpStatus.CREATED)
    public Coupon createCoupon(@RequestBody Map<String, Object> body, HttpSession session) {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        String code = String.valueOf(body.getOrDefault("code", "")).trim().toUpperCase(Locale.ROOT);
        if (code.length() < 3) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Coupon code must be at least 3 characters");
        if (coupons.findByCodeIgnoreCase(code).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Coupon code already exists");
        }
        Coupon c = new Coupon();
        c.code = code;
        c.description = String.valueOf(body.getOrDefault("description", "")).trim();
        c.discountType = String.valueOf(body.getOrDefault("discountType", "PERCENT")).toUpperCase(Locale.ROOT);
        c.discountValue = new BigDecimal(String.valueOf(body.getOrDefault("discountValue", "10")));
        c.minOrderAmount = new BigDecimal(String.valueOf(body.getOrDefault("minOrderAmount", "0")));
        if (body.get("maxDiscountAmount") != null && !String.valueOf(body.get("maxDiscountAmount")).isBlank()) {
            c.maxDiscountAmount = new BigDecimal(String.valueOf(body.get("maxDiscountAmount")));
        }
        if (body.get("usageLimit") != null && !String.valueOf(body.get("usageLimit")).isBlank()) {
            c.usageLimit = Integer.parseInt(String.valueOf(body.get("usageLimit")));
        }
        if (body.get("expiresAt") != null && !String.valueOf(body.get("expiresAt")).isBlank()) {
            c.expiresAt = LocalDate.parse(String.valueOf(body.get("expiresAt"))).atTime(23, 59, 59);
        }
        c.active = true;
        c = coupons.save(c);
        auditService.log(admin, "COUPON_CREATED", "COUPON", c.id, c.code);
        return c;
    }

    @DeleteMapping("/coupons/{id}")
    public Map<String, String> toggleOrDeleteCoupon(@PathVariable Long id, HttpSession session) {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        Coupon c = coupons.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Coupon not found"));
        c.active = !Boolean.TRUE.equals(c.active);
        coupons.save(c);
        auditService.log(admin, "COUPON_TOGGLED", "COUPON", c.id, c.code + " active=" + c.active);
        return Map.of("message", c.active ? "Coupon activated" : "Coupon deactivated");
    }

    // ---- RETURNS & REFUNDS ----

    @GetMapping("/returns")
    public List<ReturnRequest> listReturns(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return returnRequests.findAllByOrderByCreatedAtDesc();
    }

    @PutMapping("/returns/{id}")
    @Transactional
    public Map<String, Object> processReturn(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        ReturnRequest rr = returnRequests.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Return request not found"));
        String status = String.valueOf(body.getOrDefault("status", "")).toUpperCase(Locale.ROOT);
        if (!List.of("APPROVED", "REJECTED", "PICKED_UP", "REFUNDED").contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported return status");
        }
        rr.status = status;
        rr.adminNote = String.valueOf(body.getOrDefault("adminNote", ""));
        rr.updatedAt = LocalDateTime.now();
        if (body.get("refundAmount") != null && !String.valueOf(body.get("refundAmount")).isBlank()) {
            rr.refundAmount = new BigDecimal(String.valueOf(body.get("refundAmount")));
        }
        returnRequests.save(rr);

        if ("REFUNDED".equals(status)) {
            Refund ref = new Refund();
            ref.returnRequestId = rr.id;
            ref.orderId = rr.orderId;
            ref.customerId = rr.customerId;
            ref.sellerId = rr.sellerId;
            ref.amount = nz(rr.refundAmount);
            ref.reason = rr.reason;
            ref.status = "PROCESSED";
            ref.reference = "RFND-" + rr.orderNumber + "-" + rr.id;
            ref.processedBy = admin.email;
            ref.processedAt = LocalDateTime.now();
            payments.findFirstByOrderIdOrderByCreatedAtDesc(rr.orderId).ifPresent(p -> {
                ref.paymentId = p.id;
                p.status = "REFUNDED";
                p.updatedAt = LocalDateTime.now();
                payments.save(p);
                paymentTransactions.save(new PaymentTransaction(p.id, rr.orderId, "REFUND",
                        ref.amount, "PROCESSED", ref.reference, rr.reason));
            });
            refunds.save(ref);

            orders.findById(rr.orderId).ifPresent(o -> {
                o.paymentStatus = "REFUNDED";
                orders.save(o);
            });
            // Restore stock for returned order items
            for (OrderItem item : orderItems.findByOrderId(rr.orderId)) {
                products.findByIdForUpdate(item.productId).ifPresent(p -> {
                    int before = p.stock == null ? 0 : p.stock;
                    p.stock = before + item.quantity;
                    products.save(p);
                    inventoryService.recordMovement(p, item.variantId, "RETURN_RESTORE",
                            item.quantity, before, p.stock, rr.orderNumber, "Returned & refunded", admin.id);
                });
            }
        }
        notifications.notifyUser(rr.customerId, "RETURN_UPDATE",
                "Return " + status + " for " + rr.orderNumber, rr.adminNote, "/orders.html");
        auditService.log(admin, "RETURN_" + status, "RETURN", rr.id, "Order " + rr.orderNumber);
        return Map.of("message", "Return updated to " + status, "status", status);
    }

    @GetMapping("/refunds")
    public List<Refund> listRefunds(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return refunds.findAllByOrderByCreatedAtDesc();
    }

    // ---- SELLER PAYOUTS ----

    @GetMapping("/payouts")
    public List<SellerPayout> listPayouts(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return payouts.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping("/payouts")
    @ResponseStatus(HttpStatus.CREATED)
    public SellerPayout recordPayout(@RequestBody Map<String, Object> body, HttpSession session) {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        Long sellerId = Long.valueOf(String.valueOf(body.get("sellerId")));
        BigDecimal amount = new BigDecimal(String.valueOf(body.get("amount")));
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payout amount must be positive");
        }
        SellerPayout p = new SellerPayout();
        p.sellerId = sellerId;
        p.amount = amount;
        p.reference = String.valueOf(body.getOrDefault("reference", "PAYOUT-" + System.currentTimeMillis()));
        p.note = String.valueOf(body.getOrDefault("note", "Seller settlement"));
        p.status = "PAID";
        p.processedBy = admin.id;
        p.paidAt = LocalDateTime.now();
        p = payouts.save(p);
        notifications.notifyUser(sellerId, "PAYOUT_SENT", "Payout processed: ₹" + amount,
                "Reference: " + p.reference, "/seller.html#reports");
        auditService.log(admin, "SELLER_PAYOUT_RECORDED", "PAYOUT", p.id, "Seller=" + sellerId + " amount=" + amount);
        return p;
    }

    // ---- ADMIN ANALYTICS (Growth, Category, Revenue, Order Trends) ----

    @GetMapping("/analytics")
    public Map<String, Object> analytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        LocalDate start = from != null ? from : LocalDate.now().minusDays(30);
        LocalDate end = to != null ? to : LocalDate.now();

        List<ShopOrder> rangeOrders = orders.findAll().stream()
                .filter(o -> {
                    LocalDate d = o.createdAt == null ? LocalDate.now() : o.createdAt.toLocalDate();
                    return !d.isBefore(start) && !d.isAfter(end);
                }).toList();

        Map<String, BigDecimal> salesByDay = new TreeMap<>();
        Map<String, Long> ordersByDay = new TreeMap<>();
        Map<String, Long> statusDist = new LinkedHashMap<>();
        for (ShopOrder o : rangeOrders) {
            String day = o.createdAt == null ? LocalDate.now().toString() : o.createdAt.toLocalDate().toString();
            ordersByDay.merge(day, 1L, Long::sum);
            statusDist.merge(o.status == null ? "UNKNOWN" : o.status, 1L, Long::sum);
            if (!"CANCELLED".equals(o.status)) {
                salesByDay.merge(day, nz(o.totalAmount), BigDecimal::add);
            }
        }

        // Monthly customer & seller growth
        Map<String, Long> customerGrowth = new TreeMap<>();
        Map<String, Long> sellerGrowth = new TreeMap<>();
        for (AppUser u : users.findAll()) {
            String month = u.createdAt == null ? "2026-01" : u.createdAt.toLocalDate().toString().substring(0, 7);
            if ("CUSTOMER".equals(u.role)) customerGrowth.merge(month, 1L, Long::sum);
            if ("SELLER".equals(u.role)) sellerGrowth.merge(month, 1L, Long::sum);
        }

        Map<Long, Product> productMap = products.findAll().stream().collect(Collectors.toMap(p -> p.id, p -> p));
        Map<Long, String> catMap = categories.findAll().stream().collect(Collectors.toMap(c -> c.id, c -> c.name));
        Map<String, BigDecimal> categorySales = new LinkedHashMap<>();
        for (OrderItem oi : orderItems.findAll()) {
            Product p = productMap.get(oi.productId);
            String cname = p != null && p.categoryId != null ? catMap.getOrDefault(p.categoryId, "Other") : "Other";
            categorySales.merge(cname, nz(oi.lineTotal), BigDecimal::add);
        }

        return Map.of(
                "from", start.toString(),
                "to", end.toString(),
                "salesTrend", salesByDay,
                "orderTrend", ordersByDay,
                "orderStatusDistribution", statusDist,
                "customerGrowth", customerGrowth,
                "sellerGrowth", sellerGrowth,
                "categoryAnalytics", categorySales);
    }

    // ---- AUDIT LOGS ----

    @GetMapping("/audit-logs")
    public List<AuditLog> getAuditLogs(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return auditLogs.findTop200ByOrderByCreatedAtDesc();
    }

    // ---- PLATFORM SETTINGS & UPI QR IMAGE UPLOAD ----

    @GetMapping("/settings")
    public Map<String, String> getSettings(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return platformSettings.getAllAdminSettings();
    }

    @PutMapping("/settings")
    public Map<String, String> updateSettings(@RequestBody Map<String, String> body, HttpSession session) {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        if (body.containsKey("qrImageUrl")) platformSettings.set(PlatformSettingService.UPI_QR_IMAGE_URL, body.get("qrImageUrl"), admin.id);
        if (body.containsKey("upiId")) platformSettings.set(PlatformSettingService.UPI_ID, body.get("upiId"), admin.id);
        if (body.containsKey("merchantName")) platformSettings.set(PlatformSettingService.UPI_MERCHANT_NAME, body.get("merchantName"), admin.id);
        if (body.containsKey("freeDeliveryThreshold")) platformSettings.set(PlatformSettingService.FREE_DELIVERY_THRESHOLD, body.get("freeDeliveryThreshold"), admin.id);
        if (body.containsKey("deliveryCharge")) platformSettings.set(PlatformSettingService.DELIVERY_CHARGE, body.get("deliveryCharge"), admin.id);
        if (body.containsKey("productModerationEnabled")) platformSettings.set(PlatformSettingService.PRODUCT_MODERATION_ENABLED, body.get("productModerationEnabled"), admin.id);
        auditService.log(admin, "SETTINGS_UPDATED", "SETTINGS", "GLOBAL", body.keySet().toString());
        return platformSettings.getAllAdminSettings();
    }

    @PostMapping(value = "/settings/qr-image", consumes = "multipart/form-data")
    public Map<String, String> uploadQrImage(@RequestPart("file") MultipartFile file, HttpSession session) throws IOException {
        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");
        if (file.isEmpty() || file.getSize() > 5 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a PNG/JPEG QR image up to 5 MB");
        }
        String ext = validateImageExt(file);
        Files.createDirectories(uploadDirectory);
        String filename = "upi-qr-" + UUID.randomUUID() + ext;
        Path dest = uploadDirectory.resolve(filename).normalize();
        if (!dest.getParent().equals(uploadDirectory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid file path");
        }
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
        }
        String url = "/uploads/" + filename;
        platformSettings.set(PlatformSettingService.UPI_QR_IMAGE_URL, url, admin.id);
        auditService.log(admin, "UPI_QR_UPLOADED", "SETTINGS", "UPI_QR", url);
        return Map.of("qrImageUrl", url, "message", "UPI QR image uploaded successfully");
    }

    // ---- CSV EXPORTS ----

    @GetMapping(value = "/reports/export", produces = "text/csv")
    public ResponseEntity<String> exportReport(
            @RequestParam(defaultValue = "orders") String type,
            HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        String csv;
        String filename;
        switch (type.toLowerCase(Locale.ROOT)) {
            case "sellers" -> {
                List<List<Object>> rows = sellersDetailed(session).stream()
                        .map(m -> List.of(m.get("id"), m.get("fullName"), m.get("shopName"), m.get("status"),
                                m.get("totalOrders"), m.get("totalSales"), m.get("totalCommission"), m.get("sellerEarnings"), m.get("paidOut")))
                        .toList();
                csv = csvExportService.toCsv(List.of("ID", "Seller", "Shop", "Status", "Orders", "GrossSales", "Commission", "Earnings", "PaidOut"), rows);
                filename = "mivorashop-sellers.csv";
            }
            case "customers" -> {
                List<List<Object>> rows = users.findByRole("CUSTOMER").stream()
                        .map(u -> List.<Object>of(u.id, u.fullName, u.email, u.status, orders.countByCustomerId(u.id)))
                        .toList();
                csv = csvExportService.toCsv(List.of("ID", "Name", "Email", "Status", "Orders"), rows);
                filename = "mivorashop-customers.csv";
            }
            case "finances" -> {
                List<List<Object>> rows = paymentTransactions.findAllByOrderByCreatedAtDesc().stream()
                        .map(tx -> List.<Object>of(tx.id, tx.orderId, tx.transactionType, tx.amount, tx.status, tx.reference, tx.createdAt))
                        .toList();
                csv = csvExportService.toCsv(List.of("TxID", "OrderID", "Type", "Amount", "Status", "Reference", "Date"), rows);
                filename = "mivorashop-finances.csv";
            }
            default -> {
                List<List<Object>> rows = orders.findAll().stream()
                        .map(o -> List.<Object>of(o.orderNumber, o.customerName, o.shippingCity, o.totalAmount, o.commissionAmount,
                                o.paymentMethod, o.paymentStatus, o.status, o.createdAt))
                        .toList();
                csv = csvExportService.toCsv(List.of("OrderNumber", "Customer", "City", "Total", "Commission", "PaymentMethod", "PaymentStatus", "Status", "Date"), rows);
                filename = "mivorashop-orders.csv";
            }
        }
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    private String validateImageExt(MultipartFile file) throws IOException {
        String ct = file.getContentType();
        try (InputStream in = file.getInputStream(); ImageInputStream iis = ImageIO.createImageInputStream(in)) {
            if (iis == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image file");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid image format");
            ImageReader r = readers.next();
            try {
                r.setInput(iis, true, true);
                String fmt = r.getFormatName().toLowerCase(Locale.ROOT);
                if ("png".equals(fmt) && "image/png".equals(ct)) return ".png";
                if (("jpeg".equals(fmt) || "jpg".equals(fmt)) && "image/jpeg".equals(ct)) return ".jpg";
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only PNG and JPEG images are allowed");
            } finally {
                r.dispose();
            }
        }
    }

    private BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
}
