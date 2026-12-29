package com.mivorashop.controller;

import com.mivorashop.*;
import com.mivorashop.entity.*;
import com.mivorashop.repository.*;
import com.mivorashop.service.*;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping("/api")
public class CustomerFeatureController {

    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final ProductVariantRepository productVariants;
    private final ProductPriceHistoryRepository priceHistory;
    private final CategoryRepository categories;
    private final UserRepository users;
    private final SellerProfileRepository sellerProfiles;
    private final AddressRepository addresses;
    private final WishlistItemRepository wishlist;
    private final CartRepository carts;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final SellerSubOrderRepository subOrders;
    private final OrderTimelineEventRepository timelineEvents;
    private final PaymentRepository payments;
    private final ReviewRepository reviews;
    private final ReturnRequestRepository returnRequests;
    private final RefundRepository refunds;
    private final RecentlyViewedRepository recentlyViewed;
    private final ProductAlertRepository productAlerts;
    private final CouponService couponService;
    private final PlatformSettingService platformSettings;
    private final InventoryService inventoryService;
    private final InvoiceService invoiceService;
    private final NotificationService notifications;
    private final AuditService auditService;

    public CustomerFeatureController(
            ProductRepository products,
            ProductImageRepository productImages,
            ProductVariantRepository productVariants,
            ProductPriceHistoryRepository priceHistory,
            CategoryRepository categories,
            UserRepository users,
            SellerProfileRepository sellerProfiles,
            AddressRepository addresses,
            WishlistItemRepository wishlist,
            CartRepository carts,
            OrderRepository orders,
            OrderItemRepository orderItems,
            SellerSubOrderRepository subOrders,
            OrderTimelineEventRepository timelineEvents,
            PaymentRepository payments,
            ReviewRepository reviews,
            ReturnRequestRepository returnRequests,
            RefundRepository refunds,
            RecentlyViewedRepository recentlyViewed,
            ProductAlertRepository productAlerts,
            CouponService couponService,
            PlatformSettingService platformSettings,
            InventoryService inventoryService,
            InvoiceService invoiceService,
            NotificationService notifications,
            AuditService auditService) {
        this.products = products;
        this.productImages = productImages;
        this.productVariants = productVariants;
        this.priceHistory = priceHistory;
        this.categories = categories;
        this.users = users;
        this.sellerProfiles = sellerProfiles;
        this.addresses = addresses;
        this.wishlist = wishlist;
        this.carts = carts;
        this.orders = orders;
        this.orderItems = orderItems;
        this.subOrders = subOrders;
        this.timelineEvents = timelineEvents;
        this.payments = payments;
        this.reviews = reviews;
        this.returnRequests = returnRequests;
        this.refunds = refunds;
        this.recentlyViewed = recentlyViewed;
        this.productAlerts = productAlerts;
        this.couponService = couponService;
        this.platformSettings = platformSettings;
        this.inventoryService = inventoryService;
        this.invoiceService = invoiceService;
        this.notifications = notifications;
        this.auditService = auditService;
    }

    // ---- CATALOG DISCOVERY (Paginated + Facets + Home Sections + Rich Product Detail) ----

    @GetMapping("/catalog/search")
    public Map<String, Object> searchCatalog(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String color,
            @RequestParam(required = false) String size,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(required = false) Boolean discounted,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int sizePage) {

        List<Product> active = products.findByStatusOrderByCreatedAtDesc("ACTIVE").stream()
                .filter(p -> p.approvalStatus == null || "APPROVED".equalsIgnoreCase(p.approvalStatus))
                .toList();

        // Build facets from all active products
        Set<String> brands = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Set<String> colors = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Set<String> sizes = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Product p : active) {
            if (p.brand != null && !p.brand.isBlank()) brands.add(p.brand.trim());
            if (p.color != null && !p.color.isBlank()) {
                for (String c : p.color.split(",")) if (!c.isBlank()) colors.add(c.trim());
            }
            if (p.size != null && !p.size.isBlank()) {
                for (String s : p.size.split(",")) if (!s.isBlank()) sizes.add(s.trim());
            }
        }

        String term = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        String brandF = brand == null ? "" : brand.trim().toLowerCase(Locale.ROOT);
        String colorF = color == null ? "" : color.trim().toLowerCase(Locale.ROOT);
        String sizeF = size == null ? "" : size.trim().toLowerCase(Locale.ROOT);

        List<Product> filtered = new ArrayList<>(active.stream()
                .filter(p -> categoryId == null || categoryId.equals(p.categoryId))
                .filter(p -> term.isEmpty() || contains(p.name, term) || contains(p.description, term)
                        || contains(p.brand, term) || contains(p.fabric, term) || contains(p.material, term))
                .filter(p -> brandF.isEmpty() || contains(p.brand, brandF))
                .filter(p -> minPrice == null || (p.price != null && p.price.compareTo(minPrice) >= 0))
                .filter(p -> maxPrice == null || (p.price != null && p.price.compareTo(maxPrice) <= 0))
                .filter(p -> colorF.isEmpty() || contains(p.color, colorF))
                .filter(p -> sizeF.isEmpty() || contains(p.size, sizeF))
                .filter(p -> minRating == null || (p.ratingAvg != null && p.ratingAvg.compareTo(minRating) >= 0))
                .filter(p -> !Boolean.TRUE.equals(inStock) || (p.stock != null && p.stock > 0))
                .filter(p -> !Boolean.TRUE.equals(discounted)
                        || (p.discountPercentage != null && p.discountPercentage.compareTo(BigDecimal.ZERO) > 0)
                        || (p.originalPrice != null && p.price != null && p.originalPrice.compareTo(p.price) > 0))
                .toList());

        switch (sort == null ? "newest" : sort.toLowerCase(Locale.ROOT)) {
            case "price_asc" -> filtered.sort(Comparator.comparing(p -> p.price == null ? BigDecimal.ZERO : p.price));
            case "price_desc" -> filtered.sort(Comparator.comparing((Product p) -> p.price == null ? BigDecimal.ZERO : p.price).reversed());
            case "popular" -> filtered.sort(Comparator.comparing((Product p) -> p.soldCount == null ? 0L : p.soldCount)
                    .thenComparing(p -> p.viewCount == null ? 0L : p.viewCount).reversed());
            case "rating" -> filtered.sort(Comparator.comparing((Product p) -> p.ratingAvg == null ? BigDecimal.ZERO : p.ratingAvg).reversed());
            default -> { /* already newest */ }
        }

        int safeSize = Math.max(1, Math.min(sizePage, 60));
        int safePage = Math.max(0, page);
        int totalElements = filtered.size();
        int totalPages = (int) Math.ceil((double) totalElements / safeSize);
        int from = Math.min(safePage * safeSize, totalElements);
        int to = Math.min(from + safeSize, totalElements);

        List<Map<String, Object>> items = filtered.subList(from, to).stream().map(this::productCard).toList();
        return Map.of(
                "items", items,
                "page", safePage,
                "size", safeSize,
                "totalElements", totalElements,
                "totalPages", totalPages,
                "facets", Map.of("brands", brands, "colors", colors, "sizes", sizes));
    }

    @GetMapping("/catalog/home-sections")
    public Map<String, Object> homeSections(HttpSession session) {
        List<Product> active = products.findByStatusOrderByCreatedAtDesc("ACTIVE").stream()
                .filter(p -> p.approvalStatus == null || "APPROVED".equalsIgnoreCase(p.approvalStatus))
                .toList();

        List<Map<String, Object>> featured = active.stream()
                .filter(p -> Boolean.TRUE.equals(p.featured)).limit(8).map(this::productCard).toList();
        if (featured.isEmpty()) {
            featured = active.stream().limit(8).map(this::productCard).toList();
        }
        List<Map<String, Object>> latest = active.stream().limit(8).map(this::productCard).toList();
        List<Map<String, Object>> trending = active.stream()
                .sorted(Comparator.comparing((Product p) -> Boolean.TRUE.equals(p.trending) ? 1 : 0)
                        .thenComparing(p -> p.viewCount == null ? 0L : p.viewCount).reversed())
                .limit(8).map(this::productCard).toList();
        List<Map<String, Object>> bestSelling = active.stream()
                .sorted(Comparator.comparing((Product p) -> p.soldCount == null ? 0L : p.soldCount).reversed())
                .limit(8).map(this::productCard).toList();
        List<Map<String, Object>> discounted = active.stream()
                .filter(p -> (p.discountPercentage != null && p.discountPercentage.compareTo(BigDecimal.ZERO) > 0)
                        || (p.originalPrice != null && p.price != null && p.originalPrice.compareTo(p.price) > 0))
                .limit(8).map(this::productCard).toList();
        List<Map<String, Object>> recommended = active.stream()
                .sorted(Comparator.comparing((Product p) -> p.ratingAvg == null ? BigDecimal.ZERO : p.ratingAvg)
                        .thenComparing(p -> p.soldCount == null ? 0L : p.soldCount).reversed())
                .limit(8).map(this::productCard).toList();

        List<Map<String, Object>> recent = List.of();
        AppUser user = ApiSupport.optionalCurrent(session, users);
        if (user != null) {
            recent = recentlyViewed.findByCustomerIdOrderByViewedAtDesc(user.id).stream()
                    .limit(6)
                    .map(rv -> products.findById(rv.productId).orElse(null))
                    .filter(p -> p != null && "ACTIVE".equals(p.status))
                    .map(this::productCard)
                    .toList();
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("featured", featured);
        result.put("latest", latest);
        result.put("trending", trending);
        result.put("bestSelling", bestSelling);
        result.put("discounted", discounted);
        result.put("recommended", recommended);
        result.put("recentlyViewed", recent);
        result.put("categories", categories.findAll().stream().filter(c -> !Boolean.FALSE.equals(c.active)).toList());
        return result;
    }

    @GetMapping("/catalog/products/{id}/full")
    @Transactional
    public Map<String, Object> getProductFull(@PathVariable Long id, HttpSession session) {
        Product product = products.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        if (!"ACTIVE".equals(product.status)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not available");
        }
        product.viewCount = (product.viewCount == null ? 0L : product.viewCount) + 1;
        products.save(product);

        AppUser current = ApiSupport.optionalCurrent(session, users);
        if (current != null && "CUSTOMER".equals(current.role)) {
            var rvOpt = recentlyViewed.findByCustomerIdAndProductId(current.id, product.id);
            RecentlyViewed rv = rvOpt.orElseGet(() -> new RecentlyViewed(current.id, product.id));
            rv.viewedAt = LocalDateTime.now();
            recentlyViewed.save(rv);
        }

        AppUser seller = product.sellerId == null ? null : users.findById(product.sellerId).orElse(null);
        SellerProfile sp = product.sellerId == null ? null : sellerProfiles.findByUserId(product.sellerId).orElse(null);
        Category category = product.categoryId == null ? null : categories.findById(product.categoryId).orElse(null);
        List<ProductImage> imgs = productImages.findByProductIdOrderBySortOrderAscIdAsc(product.id);
        List<ProductVariant> vars = productVariants.findByProductIdAndActiveTrueOrderByIdAsc(product.id);
        List<Review> revs = reviews.findByProductIdOrderByCreatedAtDesc(product.id);
        List<ProductPriceHistory> pHist = priceHistory.findByProductIdOrderByChangedAtDesc(product.id);

        List<Map<String, Object>> related = products.findByStatusOrderByCreatedAtDesc("ACTIVE").stream()
                .filter(p -> !p.id.equals(product.id) && Objects.equals(p.categoryId, product.categoryId))
                .limit(4)
                .map(this::productCard)
                .toList();

        boolean inWishlist = current != null && "CUSTOMER".equals(current.role)
                && wishlist.findByCustomerIdAndProductId(current.id, product.id).isPresent();

        Map<String, Object> sellerInfo = new LinkedHashMap<>();
        sellerInfo.put("id", seller == null ? null : seller.id);
        sellerInfo.put("name", seller == null ? "Marketplace seller" : seller.fullName);
        sellerInfo.put("shopName", seller == null ? "" : seller.shopName);
        sellerInfo.put("city", sp != null && sp.city != null ? sp.city : (seller == null ? "" : seller.city));
        sellerInfo.put("state", sp != null && sp.state != null ? sp.state : (seller == null ? "" : seller.state));
        sellerInfo.put("ratingAvg", sp != null && sp.ratingAvg != null ? sp.ratingAvg : BigDecimal.ZERO);
        sellerInfo.put("totalRatings", sp != null && sp.totalRatings != null ? sp.totalRatings : 0);
        sellerInfo.put("performanceScore", sp != null && sp.performanceScore != null ? sp.performanceScore : BigDecimal.valueOf(100));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("product", productCard(product));
        out.put("category", category);
        out.put("images", imgs);
        out.put("variants", vars);
        out.put("seller", sellerInfo);
        out.put("reviews", revs);
        out.put("priceHistory", pHist);
        out.put("relatedProducts", related);
        out.put("inWishlist", inWishlist);
        return out;
    }

    @GetMapping("/catalog/compare")
    public List<Map<String, Object>> compareProducts(@RequestParam List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        return ids.stream().distinct().limit(4)
                .map(id -> products.findById(id).orElse(null))
                .filter(p -> p != null && "ACTIVE".equals(p.status))
                .map(this::productCard)
                .toList();
    }

    @GetMapping("/catalog/payment-config")
    public Map<String, String> publicPaymentConfig() {
        return platformSettings.getPublicPaymentConfig();
    }

    @GetMapping("/coupons/active")
    public List<Map<String, Object>> activeCoupons() {
        return List.of(); // Use validate endpoint to prevent enumeration unless listed explicitly
    }

    @PostMapping("/coupons/validate")
    public Map<String, Object> validateCoupon(@RequestBody Map<String, Object> body, HttpSession session) {
        ApiSupport.current(session, users);
        String code = String.valueOf(body.getOrDefault("code", "")).trim();
        BigDecimal subtotal = new BigDecimal(String.valueOf(body.getOrDefault("subtotal", "0")));
        CouponService.CouponResult res = couponService.validateAndCompute(code, subtotal);
        BigDecimal afterDiscount = subtotal.subtract(res.discountAmount()).max(BigDecimal.ZERO);
        BigDecimal delivery = platformSettings.calculateDeliveryCharge(afterDiscount);
        return Map.of(
                "code", res.coupon() == null ? "" : res.coupon().code,
                "description", res.coupon() == null || res.coupon().description == null ? "" : res.coupon().description,
                "discountAmount", res.discountAmount(),
                "deliveryCharge", delivery,
                "finalTotal", afterDiscount.add(delivery));
    }

    // ---- WISHLIST ----

    @GetMapping("/wishlist")
    public List<Map<String, Object>> getWishlist(HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        List<Map<String, Object>> out = new ArrayList<>();
        for (WishlistItem wi : wishlist.findByCustomerIdOrderByCreatedAtDesc(customer.id)) {
            products.findById(wi.productId).ifPresent(p -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("wishlistItemId", wi.id);
                row.put("addedAt", wi.createdAt);
                row.put("available", "ACTIVE".equals(p.status) && p.stock != null && p.stock > 0);
                row.put("product", productCard(p));
                out.add(row);
            });
        }
        return out;
    }

    @PostMapping("/wishlist/{productId}")
    public Map<String, Object> addToWishlist(@PathVariable Long productId, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        products.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        var existing = wishlist.findByCustomerIdAndProductId(customer.id, productId);
        WishlistItem item = existing.orElseGet(() -> wishlist.save(new WishlistItem(customer.id, productId)));
        return Map.of("message", "Added to wishlist", "id", item.id);
    }

    @DeleteMapping("/wishlist/{productId}")
    @Transactional
    public Map<String, String> removeFromWishlist(@PathVariable Long productId, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        wishlist.deleteByCustomerIdAndProductId(customer.id, productId);
        return Map.of("message", "Removed from wishlist");
    }

    @PostMapping("/wishlist/{productId}/move-to-cart")
    @Transactional
    public Map<String, String> moveWishlistToCart(@PathVariable Long productId, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        Product product = products.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        if (!"ACTIVE".equals(product.status) || product.stock == null || product.stock < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Product is currently out of stock");
        }
        CartItem cartItem = carts.findByCustomerIdAndProductId(customer.id, productId)
                .orElseGet(() -> new CartItem(customer.id, productId, 0));
        int nextQty = (cartItem.quantity == null ? 0 : cartItem.quantity) + 1;
        if (nextQty > product.stock) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Insufficient stock");
        }
        cartItem.quantity = nextQty;
        carts.save(cartItem);
        wishlist.deleteByCustomerIdAndProductId(customer.id, productId);
        return Map.of("message", "Moved to cart");
    }

    // ---- CUSTOMER ADDRESSES ----

    public record AddressRequest(
            String label,
            @NotBlank @Size(max = 100) String recipientName,
            @NotBlank @Size(max = 20) String phone,
            @NotBlank @Size(max = 500) String streetAddress,
            @NotBlank @Size(max = 100) String city,
            @NotBlank @Size(max = 100) String state,
            @NotBlank @Size(max = 20) String postalCode,
            String country,
            Boolean isDefault
    ) {}

    @GetMapping("/customer/addresses")
    public List<Address> listAddresses(HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        return addresses.findByCustomerIdOrderByIsDefaultDescCreatedAtDesc(customer.id);
    }

    @PostMapping("/customer/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Address addAddress(@Valid @RequestBody AddressRequest r, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        List<Address> existing = addresses.findByCustomerIdOrderByIsDefaultDescCreatedAtDesc(customer.id);
        boolean makeDefault = Boolean.TRUE.equals(r.isDefault()) || existing.isEmpty();
        if (makeDefault) {
            for (Address a : existing) { a.isDefault = false; addresses.save(a); }
        }
        Address a = new Address();
        a.customerId = customer.id;
        copyAddress(r, a);
        a.isDefault = makeDefault;
        return addresses.save(a);
    }

    @PutMapping("/customer/addresses/{id}")
    @Transactional
    public Address updateAddress(@PathVariable Long id, @Valid @RequestBody AddressRequest r, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        Address a = addresses.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Address not found"));
        if (!customer.id.equals(a.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your address");
        }
        copyAddress(r, a);
        if (Boolean.TRUE.equals(r.isDefault())) {
            for (Address other : addresses.findByCustomerIdOrderByIsDefaultDescCreatedAtDesc(customer.id)) {
                other.isDefault = other.id.equals(id);
                addresses.save(other);
            }
            a.isDefault = true;
        }
        return addresses.save(a);
    }

    @PostMapping("/customer/addresses/{id}/default")
    @Transactional
    public Map<String, String> setDefaultAddress(@PathVariable Long id, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        List<Address> list = addresses.findByCustomerIdOrderByIsDefaultDescCreatedAtDesc(customer.id);
        boolean found = false;
        for (Address a : list) {
            if (a.id.equals(id)) {
                if (!customer.id.equals(a.customerId)) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your address");
                }
                a.isDefault = true;
                found = true;
            } else {
                a.isDefault = false;
            }
            addresses.save(a);
        }
        if (!found) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Address not found");
        return Map.of("message", "Default address updated");
    }

    @DeleteMapping("/customer/addresses/{id}")
    public Map<String, String> deleteAddress(@PathVariable Long id, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        Address a = addresses.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Address not found"));
        if (!customer.id.equals(a.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not your address");
        }
        addresses.delete(a);
        return Map.of("message", "Address deleted");
    }

    private void copyAddress(AddressRequest r, Address a) {
        a.label = (r.label() == null || r.label().isBlank()) ? "Home" : r.label().trim();
        a.recipientName = r.recipientName().trim();
        a.phone = r.phone().trim();
        a.streetAddress = r.streetAddress().trim();
        a.city = r.city().trim();
        a.state = r.state().trim();
        a.postalCode = r.postalCode().trim();
        a.country = (r.country() == null || r.country().isBlank()) ? "India" : r.country().trim();
    }

    // ---- PRODUCT REVIEWS (WITH PURCHASE VERIFICATION) ----

    public record ReviewRequest(
            @NotNull @Min(1) @Max(5) Integer rating,
            @Min(1) @Max(5) Integer sellerRating,
            @Size(max = 180) String title,
            @NotBlank @Size(max = 2000) String comment
    ) {}

    @PostMapping("/products/{productId}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Review addReview(@PathVariable Long productId, @Valid @RequestBody ReviewRequest r, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        Product product = products.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));

        // Verify purchase from customer's actual non-cancelled orders
        Long verifiedOrderId = null;
        for (ShopOrder o : orders.findByCustomerIdOrderByCreatedAtDesc(customer.id)) {
            if ("CANCELLED".equals(o.status)) continue;
            boolean bought = orderItems.findByOrderId(o.id).stream()
                    .anyMatch(item -> productId.equals(item.productId));
            if (bought) {
                verifiedOrderId = o.id;
                break;
            }
        }

        Review review = reviews.findByCustomerIdAndProductId(customer.id, productId)
                .orElseGet(Review::new);
        review.productId = productId;
        review.sellerId = product.sellerId == null ? 0L : product.sellerId;
        review.customerId = customer.id;
        review.customerName = customer.fullName;
        review.orderId = verifiedOrderId;
        review.rating = r.rating();
        review.sellerRating = r.sellerRating() == null ? r.rating() : r.sellerRating();
        review.title = r.title() == null ? null : r.title().trim();
        review.comment = r.comment().trim();
        review.verifiedPurchase = verifiedOrderId != null;
        review = reviews.save(review);

        // Recompute product rating average
        List<Review> all = reviews.findByProductIdOrderByCreatedAtDesc(productId);
        double avg = all.stream().mapToInt(rv -> rv.rating).average().orElse(0.0);
        product.ratingAvg = BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP);
        product.reviewCount = all.size();
        products.save(product);

        // Recompute seller rating average
        if (product.sellerId != null && product.sellerId > 0) {
            List<Review> sellerReviews = reviews.findBySellerIdOrderByCreatedAtDesc(product.sellerId);
            double sAvg = sellerReviews.stream()
                    .mapToInt(rv -> rv.sellerRating == null ? rv.rating : rv.sellerRating)
                    .average().orElse(0.0);
            sellerProfiles.findByUserId(product.sellerId).ifPresent(sp -> {
                sp.ratingAvg = BigDecimal.valueOf(sAvg).setScale(2, RoundingMode.HALF_UP);
                sp.totalRatings = sellerReviews.size();
                sp.updatedAt = LocalDateTime.now();
                sellerProfiles.save(sp);
            });
            notifications.notifyUser(product.sellerId, "NEW_REVIEW",
                    "New " + r.rating() + "★ review on " + product.name,
                    customer.fullName + (review.verifiedPurchase ? " (Verified Purchase)" : "") + ": " + r.comment(),
                    "/seller.html#feedback");
        }
        return review;
    }

    // ---- PRODUCT ALERTS (PRICE DROP & BACK IN STOCK) ----

    @PostMapping("/customer/alerts")
    public ProductAlert createAlert(@RequestBody Map<String, Object> body, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        Long productId = Long.valueOf(String.valueOf(body.get("productId")));
        String type = String.valueOf(body.getOrDefault("alertType", "BACK_IN_STOCK")).toUpperCase(Locale.ROOT);
        if (!List.of("PRICE_DROP", "BACK_IN_STOCK").contains(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Alert type must be PRICE_DROP or BACK_IN_STOCK");
        }
        products.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        ProductAlert a = new ProductAlert();
        a.customerId = customer.id;
        a.productId = productId;
        a.alertType = type;
        if (body.get("targetPrice") != null && !String.valueOf(body.get("targetPrice")).isBlank()) {
            a.targetPrice = new BigDecimal(String.valueOf(body.get("targetPrice")));
        }
        return productAlerts.save(a);
    }

    @GetMapping("/customer/alerts")
    public List<ProductAlert> myAlerts(HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        return productAlerts.findByCustomerIdOrderByCreatedAtDesc(customer.id);
    }

    // ---- ORDER TRACKING, CANCELLATION, RETURNS, REFUNDS & INVOICES ----

    @GetMapping("/orders/{id}/tracking")
    public Map<String, Object> trackOrder(@PathVariable Long id, HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        ShopOrder order = orders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!customer.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This order does not belong to you");
        }
        return Map.of(
                "order", order,
                "items", orderItems.findByOrderId(order.id),
                "subOrders", subOrders.findByOrderIdOrderByIdAsc(order.id),
                "timeline", timelineEvents.findByOrderIdOrderByCreatedAtAscIdAsc(order.id),
                "payment", payments.findFirstByOrderIdOrderByCreatedAtDesc(order.id).orElse(null),
                "returns", returnRequests.findByOrderIdOrderByCreatedAtDesc(order.id),
                "refunds", refunds.findByOrderIdOrderByCreatedAtDesc(order.id));
    }

    @PostMapping("/orders/{id}/cancel")
    @Transactional
    public Map<String, String> cancelOrder(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body,
            HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        ShopOrder order = orders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!customer.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This order does not belong to you");
        }
        if (List.of("SHIPPED", "DELIVERED", "CANCELLED").contains(order.status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Order cannot be cancelled once it is " + order.status);
        }
        String reason = body == null ? "Cancelled by customer" : body.getOrDefault("reason", "Cancelled by customer");
        order.status = "CANCELLED";
        order.cancelReason = reason;
        order.cancelledAt = LocalDateTime.now();
        orders.save(order);

        // Restore stock & cancel suborders
        for (OrderItem item : orderItems.findByOrderId(order.id)) {
            item.fulfillmentStatus = "CANCELLED";
            orderItems.save(item);
            products.findByIdForUpdate(item.productId).ifPresent(p -> {
                int before = p.stock == null ? 0 : p.stock;
                p.stock = before + item.quantity;
                products.save(p);
                inventoryService.recordMovement(p, item.variantId, "CANCEL_RESTORE",
                        item.quantity, before, p.stock, order.orderNumber, "Order cancelled by customer", customer.id);
            });
        }
        for (SellerSubOrder so : subOrders.findByOrderIdOrderByIdAsc(order.id)) {
            so.status = "CANCELLED";
            so.updatedAt = LocalDateTime.now();
            subOrders.save(so);
            if (so.sellerId != null && so.sellerId > 0) {
                notifications.notifyUser(so.sellerId, "ORDER_CANCELLED",
                        "Order cancelled: " + so.subOrderNumber,
                        "Reason: " + reason, "/seller.html#orders");
            }
        }
        timelineEvents.save(new OrderTimelineEvent(order.id, null, "CANCELLED", reason, "CUSTOMER", customer.fullName));
        auditService.log(customer, "ORDER_CANCELLED", "ORDER", order.id, reason);
        return Map.of("message", "Order cancelled and stock restored");
    }

    @PostMapping("/orders/{id}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnRequest requestReturn(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        ShopOrder order = orders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!customer.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This order does not belong to you");
        }
        if (!"DELIVERED".equals(order.status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Returns are allowed only for delivered orders");
        }
        String reason = String.valueOf(body.getOrDefault("reason", "")).trim();
        if (reason.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please provide a return reason");
        }
        ReturnRequest rr = new ReturnRequest();
        rr.orderId = order.id;
        rr.orderNumber = order.orderNumber;
        rr.customerId = customer.id;
        rr.reason = reason;
        rr.description = String.valueOf(body.getOrDefault("description", "")).trim();
        rr.refundAmount = order.totalAmount;
        List<OrderItem> items = orderItems.findByOrderId(order.id);
        if (!items.isEmpty()) {
            rr.sellerId = items.get(0).sellerId;
            rr.subOrderId = items.get(0).subOrderId;
        }
        rr = returnRequests.save(rr);
        timelineEvents.save(new OrderTimelineEvent(order.id, rr.subOrderId, "RETURN_REQUESTED",
                "Return requested: " + reason, "CUSTOMER", customer.fullName));
        if (rr.sellerId != null && rr.sellerId > 0) {
            notifications.notifyUser(rr.sellerId, "RETURN_REQUESTED",
                    "Return requested for " + order.orderNumber, reason, "/seller.html#orders");
        }
        auditService.log(customer, "RETURN_REQUESTED", "RETURN", rr.id, "Order " + order.orderNumber + ": " + reason);
        return rr;
    }

    @GetMapping("/customer/returns")
    public List<ReturnRequest> myReturns(HttpSession session) {
        AppUser customer = ApiSupport.requireRole(session, users, "CUSTOMER");
        return returnRequests.findByCustomerIdOrderByCreatedAtDesc(customer.id);
    }

    @GetMapping(value = "/orders/{id}/invoice", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> downloadInvoice(@PathVariable Long id, HttpSession session) {
        AppUser user = ApiSupport.current(session, users);
        ShopOrder order = orders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!"ADMIN".equals(user.role) && !user.id.equals(order.customerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot access this invoice");
        }
        String html = invoiceService.renderHtmlInvoice(order, orderItems.findByOrderId(order.id));
        return ResponseEntity.ok()
                .header("Content-Disposition", "inline; filename=\"invoice-" + order.orderNumber + ".html\"")
                .body(html);
    }

    // ---- Helper ----

    private Map<String, Object> productCard(Product p) {
        AppUser seller = p.sellerId == null ? null : users.findById(p.sellerId).orElse(null);
        Category cat = p.categoryId == null ? null : categories.findById(p.categoryId).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id);
        m.put("name", p.name);
        m.put("description", p.description);
        m.put("price", p.price);
        m.put("originalPrice", p.originalPrice);
        m.put("discountPercentage", p.discountPercentage);
        m.put("stock", p.stock);
        m.put("imageUrl", p.imageUrl);
        m.put("brand", p.brand);
        m.put("sku", p.sku);
        m.put("categoryId", p.categoryId);
        m.put("categoryName", cat == null ? "" : cat.name);
        m.put("sellerId", p.sellerId);
        m.put("sellerName", seller == null ? "Marketplace seller" : seller.fullName);
        m.put("shopName", seller == null ? "" : seller.shopName);
        m.put("color", p.color);
        m.put("size", p.size);
        m.put("material", p.material);
        m.put("fit", p.fit);
        m.put("fabric", p.fabric);
        m.put("design", p.design);
        m.put("productLength", p.productLength);
        m.put("occasion", p.occasion);
        m.put("specificationsJson", p.specificationsJson);
        m.put("returnPolicy", p.returnPolicy);
        m.put("deliveryInfo", p.deliveryInfo);
        m.put("featured", Boolean.TRUE.equals(p.featured));
        m.put("trending", Boolean.TRUE.equals(p.trending));
        m.put("soldCount", p.soldCount == null ? 0L : p.soldCount);
        m.put("viewCount", p.viewCount == null ? 0L : p.viewCount);
        m.put("ratingAvg", p.ratingAvg == null ? BigDecimal.ZERO : p.ratingAvg);
        m.put("reviewCount", p.reviewCount == null ? 0 : p.reviewCount);
        m.put("status", p.status);
        m.put("createdAt", p.createdAt);
        return m;
    }

    private boolean contains(String v, String term) {
        return v != null && v.toLowerCase(Locale.ROOT).contains(term);
    }
}
