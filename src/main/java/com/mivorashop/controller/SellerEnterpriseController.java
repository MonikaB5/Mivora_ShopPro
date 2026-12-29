package com.mivorashop.controller;

import com.mivorashop.*;
import com.mivorashop.entity.*;
import com.mivorashop.repository.*;
import com.mivorashop.service.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/seller")
public class SellerEnterpriseController {

    private static final List<String> SUBORDER_SEQUENCE = List.of(
            "PENDING", "CONFIRMED", "PROCESSING", "PACKED", "SHIPPED", "DELIVERED");

    private final UserRepository users;
    private final SellerProfileRepository sellerProfiles;
    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final ProductVariantRepository productVariants;
    private final CategoryRepository categories;
    private final InventoryHistoryRepository inventoryHistory;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final SellerSubOrderRepository subOrders;
    private final OrderTimelineEventRepository timelineEvents;
    private final ReviewRepository reviews;
    private final ReturnRequestRepository returnRequests;
    private final SupportTicketRepository supportTickets;
    private final SellerPayoutRepository payouts;
    private final InventoryService inventoryService;
    private final NotificationService notifications;
    private final AuditService auditService;
    private final CsvExportService csvExportService;

    public SellerEnterpriseController(
            UserRepository users,
            SellerProfileRepository sellerProfiles,
            ProductRepository products,
            ProductImageRepository productImages,
            ProductVariantRepository productVariants,
            CategoryRepository categories,
            InventoryHistoryRepository inventoryHistory,
            OrderRepository orders,
            OrderItemRepository orderItems,
            SellerSubOrderRepository subOrders,
            OrderTimelineEventRepository timelineEvents,
            ReviewRepository reviews,
            ReturnRequestRepository returnRequests,
            SupportTicketRepository supportTickets,
            SellerPayoutRepository payouts,
            InventoryService inventoryService,
            NotificationService notifications,
            AuditService auditService,
            CsvExportService csvExportService) {
        this.users = users;
        this.sellerProfiles = sellerProfiles;
        this.products = products;
        this.productImages = productImages;
        this.productVariants = productVariants;
        this.categories = categories;
        this.inventoryHistory = inventoryHistory;
        this.orders = orders;
        this.orderItems = orderItems;
        this.subOrders = subOrders;
        this.timelineEvents = timelineEvents;
        this.reviews = reviews;
        this.returnRequests = returnRequests;
        this.supportTickets = supportTickets;
        this.payouts = payouts;
        this.inventoryService = inventoryService;
        this.notifications = notifications;
        this.auditService = auditService;
        this.csvExportService = csvExportService;
    }

    // ---- PROFILE ----

    @GetMapping("/profile")
    public Map<String, Object> getProfile(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        SellerProfile sp = sellerProfiles.findByUserId(seller.id).orElse(null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", seller.id);
        out.put("fullName", seller.fullName);
        out.put("email", seller.email);
        out.put("phone", seller.phone);
        out.put("shopName", seller.shopName);
        out.put("businessName", sp != null && sp.businessName != null ? sp.businessName : seller.businessName);
        out.put("shopAddress", seller.shopAddress);
        out.put("businessDetails", seller.businessDetails);
        out.put("city", sp != null && sp.city != null ? sp.city : seller.city);
        out.put("state", sp != null && sp.state != null ? sp.state : seller.state);
        out.put("postalCode", sp != null && sp.postalCode != null ? sp.postalCode : seller.postalCode);
        out.put("approvalStatus", seller.status);
        out.put("ratingAvg", sp == null ? BigDecimal.ZERO : sp.ratingAvg);
        out.put("totalRatings", sp == null ? 0 : sp.totalRatings);
        out.put("performanceScore", sp == null ? BigDecimal.valueOf(100) : sp.performanceScore);
        return out;
    }

    @PutMapping("/profile")
    @Transactional
    public Map<String, String> updateProfile(@RequestBody Map<String, String> body, HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        if (body.containsKey("shopName") && !body.get("shopName").isBlank()) seller.shopName = body.get("shopName").trim();
        if (body.containsKey("businessName")) seller.businessName = body.get("businessName").trim();
        if (body.containsKey("phone")) seller.phone = body.get("phone").trim();
        if (body.containsKey("shopAddress")) seller.shopAddress = body.get("shopAddress").trim();
        if (body.containsKey("businessDetails")) seller.businessDetails = body.get("businessDetails").trim();
        if (body.containsKey("city")) seller.city = body.get("city").trim();
        if (body.containsKey("state")) seller.state = body.get("state").trim();
        if (body.containsKey("postalCode")) seller.postalCode = body.get("postalCode").trim();
        users.save(seller);

        SellerProfile sp = sellerProfiles.findByUserId(seller.id).orElseGet(() -> {
            SellerProfile created = new SellerProfile();
            created.userId = seller.id;
            created.approvalStatus = seller.status;
            return created;
        });
        sp.shopName = seller.shopName;
        sp.businessName = seller.businessName;
        sp.mobileNumber = seller.phone;
        sp.shopAddress = seller.shopAddress;
        sp.businessDetails = seller.businessDetails;
        sp.city = seller.city;
        sp.state = seller.state;
        sp.postalCode = seller.postalCode;
        sp.updatedAt = LocalDateTime.now();
        sellerProfiles.save(sp);
        auditService.log(seller, "SELLER_PROFILE_UPDATED", "USER", seller.id, "Updated shop profile");
        return Map.of("message", "Seller profile updated");
    }

    // ---- MULTIPLE IMAGES & VARIANTS ----

    @GetMapping("/products/{productId}/images")
    public List<ProductImage> listImages(@PathVariable Long productId, HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        requireOwnedProduct(seller, productId);
        return productImages.findByProductIdOrderBySortOrderAscIdAsc(productId);
    }

    @PostMapping("/products/{productId}/images")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductImage addImage(
            @PathVariable Long productId,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        Product product = requireOwnedProduct(seller, productId);
        String url = String.valueOf(body.getOrDefault("imageUrl", "")).trim();
        if (url.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "imageUrl is required");
        boolean isPrimary = Boolean.parseBoolean(String.valueOf(body.getOrDefault("isPrimary", "false")));
        ProductImage img = new ProductImage(productId, url,
                String.valueOf(body.getOrDefault("altText", product.name)),
                Integer.parseInt(String.valueOf(body.getOrDefault("sortOrder", "0"))), isPrimary);
        if (isPrimary || product.imageUrl == null || product.imageUrl.isBlank()) {
            product.imageUrl = url;
            products.save(product);
        }
        return productImages.save(img);
    }

    @DeleteMapping("/products/{productId}/images/{imageId}")
    public Map<String, String> deleteImage(@PathVariable Long productId, @PathVariable Long imageId, HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        requireOwnedProduct(seller, productId);
        ProductImage img = productImages.findById(imageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found"));
        if (!productId.equals(img.productId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image does not belong to product");
        productImages.delete(img);
        return Map.of("message", "Image deleted");
    }

    @GetMapping("/products/{productId}/variants")
    public List<ProductVariant> listVariants(@PathVariable Long productId, HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        requireOwnedProduct(seller, productId);
        return productVariants.findByProductIdOrderByIdAsc(productId);
    }

    @PostMapping("/products/{productId}/variants")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductVariant addVariant(
            @PathVariable Long productId,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        Product product = requireOwnedProduct(seller, productId);
        ProductVariant v = new ProductVariant();
        v.productId = product.id;
        v.sku = str(body, "sku");
        v.color = str(body, "color");
        v.size = str(body, "size");
        v.material = str(body, "material");
        v.imageUrl = str(body, "imageUrl");
        v.price = body.get("price") != null && !String.valueOf(body.get("price")).isBlank()
                ? new BigDecimal(String.valueOf(body.get("price"))) : product.price;
        v.stock = Integer.parseInt(String.valueOf(body.getOrDefault("stock", "0")));
        if (v.stock < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Stock cannot be negative");
        v.active = true;
        return productVariants.save(v);
    }

    @DeleteMapping("/products/{productId}/variants/{variantId}")
    public Map<String, String> disableVariant(@PathVariable Long productId, @PathVariable Long variantId, HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        requireOwnedProduct(seller, productId);
        ProductVariant v = productVariants.findById(variantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Variant not found"));
        if (!productId.equals(v.productId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Variant mismatch");
        v.active = false;
        productVariants.save(v);
        return Map.of("message", "Variant disabled");
    }

    // ---- INVENTORY MANAGEMENT & LEDGER ----

    @GetMapping("/inventory")
    public Map<String, Object> inventoryOverview(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        List<Product> list = products.findBySellerIdOrderByCreatedAtDesc(seller.id);
        List<Product> lowStock = list.stream()
                .filter(p -> p.stock != null && p.stock > 0 && p.stock <= (p.lowStockThreshold == null ? 5 : p.lowStockThreshold))
                .toList();
        List<Product> outOfStock = list.stream()
                .filter(p -> p.stock == null || p.stock == 0)
                .toList();
        int totalUnits = list.stream().mapToInt(p -> p.stock == null ? 0 : p.stock).sum();
        return Map.of(
                "totalUnits", totalUnits,
                "lowStockCount", lowStock.size(),
                "outOfStockCount", outOfStock.size(),
                "lowStockProducts", lowStock,
                "outOfStockProducts", outOfStock,
                "allProducts", list);
    }

    @PostMapping("/inventory/{productId}/adjust")
    @Transactional
    public Map<String, Object> adjustStock(
            @PathVariable Long productId,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        Product product = products.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        if (!seller.id.equals(product.sellerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your product");
        }
        int delta = Integer.parseInt(String.valueOf(body.getOrDefault("quantityDelta", "0")));
        String type = String.valueOf(body.getOrDefault("changeType", delta >= 0 ? "REFILL" : "ADJUSTMENT")).toUpperCase(Locale.ROOT);
        String note = String.valueOf(body.getOrDefault("note", "Manual inventory adjustment"));
        int before = product.stock == null ? 0 : product.stock;
        int after = before + delta;
        if (after < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Resulting stock cannot be negative");
        }
        product.stock = after;
        products.save(product);
        inventoryService.recordMovement(product, null, type, delta, before, after, null, note, seller.id);
        auditService.log(seller, "INVENTORY_ADJUSTED", "PRODUCT", product.id, before + " -> " + after + " (" + note + ")");
        return Map.of("productId", product.id, "stockBefore", before, "stockAfter", after, "message", "Stock updated");
    }

    @GetMapping("/inventory/history")
    public List<InventoryHistory> inventoryHistoryList(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        return inventoryHistory.findBySellerIdOrderByCreatedAtDesc(seller.id);
    }

    // ---- MULTI-VENDOR SUB-ORDER FULFILLMENT (PENDING → CONFIRMED → PROCESSING → PACKED → SHIPPED → DELIVERED) ----

    @GetMapping("/suborders")
    public List<Map<String, Object>> listSubOrders(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        List<SellerSubOrder> list = subOrders.findBySellerIdOrderByCreatedAtDesc(seller.id);
        List<Map<String, Object>> out = new ArrayList<>();
        for (SellerSubOrder so : list) {
            ShopOrder parent = orders.findById(so.orderId).orElse(null);
            List<OrderItem> items = orderItems.findByOrderId(so.orderId).stream()
                    .filter(i -> seller.id.equals(i.sellerId))
                    .toList();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("subOrderId", so.id);
            m.put("orderId", so.orderId);
            m.put("orderNumber", so.orderNumber);
            m.put("subOrderNumber", so.subOrderNumber);
            m.put("customerName", parent == null ? "" : parent.customerName);
            m.put("shippingCity", so.shippingCity != null ? so.shippingCity : (parent == null ? "" : parent.shippingCity));
            m.put("shippingState", so.shippingState != null ? so.shippingState : (parent == null ? "" : parent.shippingState));
            m.put("subtotalAmount", so.subtotalAmount);
            m.put("commissionRate", so.commissionRate);
            m.put("commissionAmount", so.commissionAmount);
            m.put("sellerEarnings", so.sellerEarnings);
            m.put("paymentStatus", parent == null ? "" : parent.paymentStatus);
            m.put("status", so.status);
            m.put("trackingNumber", so.trackingNumber);
            m.put("courierName", so.courierName);
            m.put("estimatedDelivery", so.estimatedDelivery);
            m.put("createdAt", so.createdAt);
            m.put("items", items);
            int idx = SUBORDER_SEQUENCE.indexOf(so.status);
            m.put("nextStatus", (idx >= 0 && idx < SUBORDER_SEQUENCE.size() - 1) ? SUBORDER_SEQUENCE.get(idx + 1) : null);
            out.add(m);
        }
        return out;
    }

    @PutMapping("/suborders/{subOrderId}/status")
    @Transactional
    public Map<String, Object> updateSubOrderStatus(
            @PathVariable Long subOrderId,
            @RequestBody Map<String, String> body,
            HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        SellerSubOrder so = subOrders.findById(subOrderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sub-order not found"));
        if (!seller.id.equals(so.sellerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own sub-orders");
        }
        String target = body.getOrDefault("status", "").trim().toUpperCase(Locale.ROOT);
        if (!SUBORDER_SEQUENCE.contains(target)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported status: " + target);
        }
        if ("PAYMENT_PENDING".equals(so.status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot process order while payment is awaiting verification");
        }
        int currentIdx = SUBORDER_SEQUENCE.indexOf(so.status);
        int targetIdx = SUBORDER_SEQUENCE.indexOf(target);
        if (currentIdx < 0 || targetIdx != currentIdx + 1) {
            String expected = (currentIdx >= 0 && currentIdx < SUBORDER_SEQUENCE.size() - 1)
                    ? SUBORDER_SEQUENCE.get(currentIdx + 1) : "NONE";
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Sub-order must advance to " + expected);
        }
        so.status = target;
        if (body.containsKey("trackingNumber") && !body.get("trackingNumber").isBlank()) {
            so.trackingNumber = body.get("trackingNumber").trim();
        }
        if (body.containsKey("courierName") && !body.get("courierName").isBlank()) {
            so.courierName = body.get("courierName").trim();
        }
        so.updatedAt = LocalDateTime.now();
        subOrders.save(so);

        for (OrderItem oi : orderItems.findByOrderId(so.orderId)) {
            if (seller.id.equals(oi.sellerId)) {
                oi.fulfillmentStatus = target;
                orderItems.save(oi);
            }
        }

        // Sync parent order status based on all sub-orders
        ShopOrder parent = orders.findById(so.orderId).orElse(null);
        if (parent != null) {
            List<SellerSubOrder> siblings = subOrders.findByOrderIdOrderByIdAsc(parent.id);
            boolean allDelivered = siblings.stream().allMatch(s -> "DELIVERED".equals(s.status));
            boolean anyShipped = siblings.stream().anyMatch(s -> "SHIPPED".equals(s.status) || "DELIVERED".equals(s.status));
            if (allDelivered) parent.status = "DELIVERED";
            else if (anyShipped && !"SHIPPED".equals(parent.status)) parent.status = "SHIPPED";
            else if (!List.of("SHIPPED", "DELIVERED").contains(parent.status)) parent.status = "PROCESSING";
            orders.save(parent);
        }

        String note = "Sub-order " + so.subOrderNumber + " updated to " + target
                + (so.trackingNumber != null ? " (Tracking: " + so.trackingNumber + ")" : "");
        timelineEvents.save(new OrderTimelineEvent(so.orderId, so.id, target, note, "SELLER", seller.fullName));
        notifications.notifyUser(so.customerId, "ORDER_STATUS",
                "Update for " + so.subOrderNumber + ": " + target, note, "/orders.html");
        auditService.log(seller, "SUBORDER_STATUS_" + target, "SUBORDER", so.id, note);
        return Map.of("message", "Sub-order updated to " + target, "status", target);
    }

    // ---- RICH ANALYTICS (Date-Range Filtered, Real DB Data) ----

    @GetMapping("/analytics")
    public Map<String, Object> analytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        List<Product> sellerProducts = products.findBySellerIdOrderByCreatedAtDesc(seller.id);
        Map<Long, Product> productMap = sellerProducts.stream().collect(Collectors.toMap(p -> p.id, p -> p));
        Map<Long, String> catNames = categories.findAll().stream().collect(Collectors.toMap(c -> c.id, c -> c.name));

        List<OrderItem> allItems = orderItems.findBySellerId(seller.id);
        Map<Long, ShopOrder> orderMap = orders.findAllById(allItems.stream().map(i -> i.orderId).distinct().toList())
                .stream().collect(Collectors.toMap(o -> o.id, o -> o));

        LocalDate startDate = from != null ? from : LocalDate.now().minusDays(30);
        LocalDate endDate = to != null ? to : LocalDate.now();
        List<OrderItem> valid = allItems.stream()
                .filter(i -> {
                    ShopOrder o = orderMap.get(i.orderId);
                    if (o == null || "CANCELLED".equals(o.status)) return false;
                    LocalDate d = o.createdAt == null ? LocalDate.now() : o.createdAt.toLocalDate();
                    return !d.isBefore(startDate) && !d.isAfter(endDate);
                })
                .toList();

        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime weekStart = LocalDateTime.now().minusDays(7);
        LocalDateTime monthStart = LocalDateTime.now().minusDays(30);
        LocalDateTime yearStart = LocalDateTime.now().minusDays(365);

        BigDecimal daily = sumSince(allItems, orderMap, todayStart);
        BigDecimal weekly = sumSince(allItems, orderMap, weekStart);
        BigDecimal monthly = sumSince(allItems, orderMap, monthStart);
        BigDecimal yearly = sumSince(allItems, orderMap, yearStart);
        BigDecimal gross = valid.stream().map(i -> nz(i.lineTotal)).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal comm = valid.stream().map(i -> nz(i.commissionAmount)).reduce(BigDecimal.ZERO, BigDecimal::add);

        // Revenue trend by date
        Map<String, BigDecimal> dailyTrend = new TreeMap<>();
        for (OrderItem i : valid) {
            ShopOrder o = orderMap.get(i.orderId);
            String day = o.createdAt.toLocalDate().toString();
            dailyTrend.merge(day, nz(i.lineTotal), BigDecimal::add);
        }

        // Product-wise sales
        Map<String, Map<String, Object>> byProduct = new LinkedHashMap<>();
        for (OrderItem i : valid) {
            byProduct.computeIfAbsent(i.productName, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("productId", i.productId);
                m.put("productName", k);
                m.put("unitsSold", 0);
                m.put("revenue", BigDecimal.ZERO);
                return m;
            });
            Map<String, Object> row = byProduct.get(i.productName);
            row.put("unitsSold", (Integer) row.get("unitsSold") + i.quantity);
            row.put("revenue", ((BigDecimal) row.get("revenue")).add(nz(i.lineTotal)));
        }
        List<Map<String, Object>> productWise = new ArrayList<>(byProduct.values());
        productWise.sort(Comparator.comparing((Map<String, Object> m) -> (BigDecimal) m.get("revenue")).reversed());
        List<Map<String, Object>> topSelling = productWise.stream().limit(5).toList();
        List<Map<String, Object>> leastSelling = new ArrayList<>(productWise);
        Collections.reverse(leastSelling);
        leastSelling = leastSelling.stream().limit(5).toList();

        // Category-wise sales
        Map<String, BigDecimal> categoryWise = new LinkedHashMap<>();
        for (OrderItem i : valid) {
            Product p = productMap.get(i.productId);
            String cname = p != null && p.categoryId != null ? catNames.getOrDefault(p.categoryId, "Other") : "Other";
            categoryWise.merge(cname, nz(i.lineTotal), BigDecimal::add);
        }

        // Order status distribution
        Map<String, Long> statusDist = subOrders.findBySellerIdOrderByCreatedAtDesc(seller.id).stream()
                .collect(Collectors.groupingBy(s -> s.status, Collectors.counting()));

        List<ReturnRequest> sellerReturns = returnRequests.findBySellerIdOrderByCreatedAtDesc(seller.id);
        BigDecimal totalRefunds = sellerReturns.stream()
                .filter(r -> "REFUNDED".equals(r.status))
                .map(r -> nz(r.refundAmount)).reduce(BigDecimal.ZERO, BigDecimal::add);

        SellerProfile sp = sellerProfiles.findByUserId(seller.id).orElse(null);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("from", startDate.toString());
        out.put("to", endDate.toString());
        out.put("dailySales", daily);
        out.put("weeklySales", weekly);
        out.put("monthlySales", monthly);
        out.put("yearlySales", yearly);
        out.put("grossRevenue", gross);
        out.put("commission", comm);
        out.put("refunds", totalRefunds);
        out.put("netEarnings", gross.subtract(comm).subtract(totalRefunds));
        out.put("returnsCount", sellerReturns.size());
        out.put("dailyTrend", dailyTrend);
        out.put("productWiseSales", productWise);
        out.put("topSelling", topSelling);
        out.put("leastSelling", leastSelling);
        out.put("categoryWiseSales", categoryWise);
        out.put("orderStatusDistribution", statusDist);
        out.put("pendingProducts", sellerProducts.stream().filter(p -> "PENDING".equals(p.approvalStatus)).count());
        out.put("customerRating", sp == null ? BigDecimal.ZERO : sp.ratingAvg);
        out.put("performanceScore", sp == null ? BigDecimal.valueOf(100) : sp.performanceScore);
        return out;
    }

    // ---- BUSINESS REACH MAP (Real Aggregated Order Locations — NO Fabricated Data!) ----

    @GetMapping("/business-reach")
    public Map<String, Object> businessReach(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        List<SellerSubOrder> list = subOrders.findBySellerIdOrderByCreatedAtDesc(seller.id).stream()
                .filter(s -> !"CANCELLED".equals(s.status))
                .toList();

        Map<String, Map<String, Object>> byCity = new LinkedHashMap<>();
        Map<String, Map<String, Object>> byState = new LinkedHashMap<>();

        for (SellerSubOrder so : list) {
            ShopOrder o = orders.findById(so.orderId).orElse(null);
            String city = firstNonBlank(so.shippingCity, o == null ? null : o.shippingCity, "Unspecified");
            String state = firstNonBlank(so.shippingState, o == null ? null : o.shippingState, "Unspecified");

            byCity.computeIfAbsent(city + "||" + state, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("city", city);
                m.put("state", state);
                m.put("orders", 0L);
                m.put("sales", BigDecimal.ZERO);
                return m;
            });
            Map<String, Object> cm = byCity.get(city + "||" + state);
            cm.put("orders", (Long) cm.get("orders") + 1);
            cm.put("sales", ((BigDecimal) cm.get("sales")).add(nz(so.subtotalAmount)));

            byState.computeIfAbsent(state, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("state", k);
                m.put("orders", 0L);
                m.put("sales", BigDecimal.ZERO);
                return m;
            });
            Map<String, Object> sm = byState.get(state);
            sm.put("orders", (Long) sm.get("orders") + 1);
            sm.put("sales", ((BigDecimal) sm.get("sales")).add(nz(so.subtotalAmount)));
        }

        List<Map<String, Object>> cityList = new ArrayList<>(byCity.values());
        cityList.sort(Comparator.comparing((Map<String, Object> m) -> (BigDecimal) m.get("sales")).reversed());
        List<Map<String, Object>> stateList = new ArrayList<>(byState.values());
        stateList.sort(Comparator.comparing((Map<String, Object> m) -> (BigDecimal) m.get("sales")).reversed());

        return Map.of(
                "totalReachOrders", list.size(),
                "distinctCities", cityList.size(),
                "distinctStates", stateList.size(),
                "byCity", cityList,
                "byState", stateList);
    }

    // ---- CUSTOMER FEEDBACK, RETURNS & PAYOUTS ----

    @GetMapping("/feedback")
    public Map<String, Object> feedback(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        List<Review> sellerReviews = reviews.findBySellerIdOrderByCreatedAtDesc(seller.id);
        List<SupportTicket> complaints = supportTickets.findBySellerIdOrderByCreatedAtDesc(seller.id);
        double avgProductRating = sellerReviews.stream().mapToInt(r -> r.rating).average().orElse(0.0);
        double avgSellerRating = sellerReviews.stream()
                .mapToInt(r -> r.sellerRating == null ? r.rating : r.sellerRating).average().orElse(0.0);

        List<Map<String, Object>> freq = products.findBySellerIdOrderByCreatedAtDesc(seller.id).stream()
                .sorted(Comparator.comparing((Product p) -> p.soldCount == null ? 0L : p.soldCount).reversed())
                .limit(5)
                .map(p -> Map.<String, Object>of("id", p.id, "name", p.name, "soldCount", p.soldCount == null ? 0L : p.soldCount))
                .toList();

        return Map.of(
                "reviews", sellerReviews,
                "complaints", complaints,
                "avgProductRating", BigDecimal.valueOf(avgProductRating).setScale(2, RoundingMode.HALF_UP),
                "avgSellerRating", BigDecimal.valueOf(avgSellerRating).setScale(2, RoundingMode.HALF_UP),
                "totalReviews", sellerReviews.size(),
                "frequentlyPurchased", freq);
    }

    @GetMapping("/returns")
    public List<ReturnRequest> sellerReturns(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        return returnRequests.findBySellerIdOrderByCreatedAtDesc(seller.id);
    }

    @GetMapping("/payouts")
    public List<SellerPayout> sellerPayouts(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        return payouts.findBySellerIdOrderByCreatedAtDesc(seller.id);
    }

    @GetMapping(value = "/reports/export", produces = "text/csv")
    public ResponseEntity<String> exportSalesCsv(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        List<SellerSubOrder> list = subOrders.findBySellerIdOrderByCreatedAtDesc(seller.id);
        List<List<Object>> rows = new ArrayList<>();
        for (SellerSubOrder so : list) {
            rows.add(List.of(
                    so.subOrderNumber, so.orderNumber, so.status,
                    so.shippingCity == null ? "" : so.shippingCity,
                    so.shippingState == null ? "" : so.shippingState,
                    so.subtotalAmount, so.commissionRate, so.commissionAmount, so.sellerEarnings,
                    so.createdAt == null ? "" : so.createdAt.toString()));
        }
        String csv = csvExportService.toCsv(
                List.of("SubOrder", "Order", "Status", "City", "State", "GrossSales", "CommissionRate%", "Commission", "NetEarnings", "Date"),
                rows);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"seller-sales-report.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    // ---- HELPERS ----

    private Product requireOwnedProduct(AppUser seller, Long productId) {
        Product p = products.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        if (!seller.id.equals(p.sellerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this product");
        }
        return p;
    }

    private BigDecimal sumSince(List<OrderItem> items, Map<Long, ShopOrder> orderMap, LocalDateTime start) {
        return items.stream()
                .filter(i -> {
                    ShopOrder o = orderMap.get(i.orderId);
                    return o != null && !"CANCELLED".equals(o.status) && o.createdAt != null && !o.createdAt.isBefore(start);
                })
                .map(i -> nz(i.lineTotal))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }

    private String str(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : String.valueOf(v).trim();
    }

    private String firstNonBlank(String... vals) {
        for (String v : vals) if (v != null && !v.isBlank()) return v;
        return "Unspecified";
    }
}
