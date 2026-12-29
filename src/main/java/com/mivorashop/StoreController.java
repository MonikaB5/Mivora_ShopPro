
package com.mivorashop;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.mivorashop.entity.Coupon;
import com.mivorashop.entity.OrderTimelineEvent;
import com.mivorashop.entity.Payment;
import com.mivorashop.entity.PaymentTransaction;
import com.mivorashop.entity.ProductVariant;
import com.mivorashop.entity.SellerSubOrder;
import com.mivorashop.repository.OrderTimelineEventRepository;
import com.mivorashop.repository.PaymentRepository;
import com.mivorashop.repository.PaymentTransactionRepository;
import com.mivorashop.repository.ProductVariantRepository;
import com.mivorashop.repository.SellerProfileRepository;
import com.mivorashop.repository.SellerSubOrderRepository;
import com.mivorashop.service.AuditService;
import com.mivorashop.service.CouponService;
import com.mivorashop.service.InventoryService;
import com.mivorashop.service.NotificationService;
import com.mivorashop.service.PlatformSettingService;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class StoreController {

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final CartRepository carts;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final UserRepository users;
    private final CommissionPolicy commissionPolicy;
    private final SellerSubOrderRepository subOrders;
    private final OrderTimelineEventRepository timelineEvents;
    private final PaymentRepository payments;
    private final PaymentTransactionRepository paymentTransactions;
    private final ProductVariantRepository variants;
    private final SellerProfileRepository sellerProfiles;
    private final InventoryService inventoryService;
    private final CouponService couponService;
    private final PlatformSettingService platformSettings;
    private final NotificationService notificationService;
    private final AuditService auditService;

    StoreController(
            ProductRepository products,
            CategoryRepository categories,
            CartRepository carts,
            OrderRepository orders,
            OrderItemRepository orderItems,
            UserRepository users,
            CommissionPolicy commissionPolicy,
            SellerSubOrderRepository subOrders,
            OrderTimelineEventRepository timelineEvents,
            PaymentRepository payments,
            PaymentTransactionRepository paymentTransactions,
            ProductVariantRepository variants,
            SellerProfileRepository sellerProfiles,
            InventoryService inventoryService,
            CouponService couponService,
            PlatformSettingService platformSettings,
            NotificationService notificationService,
            AuditService auditService) {

        this.products = products;
        this.categories = categories;
        this.carts = carts;
        this.orders = orders;
        this.orderItems = orderItems;
        this.users = users;
        this.commissionPolicy = commissionPolicy;
        this.subOrders = subOrders;
        this.timelineEvents = timelineEvents;
        this.payments = payments;
        this.paymentTransactions = paymentTransactions;
        this.variants = variants;
        this.sellerProfiles = sellerProfiles;
        this.inventoryService = inventoryService;
        this.couponService = couponService;
        this.platformSettings = platformSettings;
        this.notificationService = notificationService;
        this.auditService = auditService;
    }

    record ProductRequest(
            @NotBlank @Size(max = 180) String name,
            @Size(max = 2000) String description,
            @NotNull @DecimalMin("0.01") BigDecimal price,
            @NotNull @Min(0) Integer stock,
            String imageUrl,
            String brand,
            Long categoryId,
            String sku,
            BigDecimal originalPrice,
            BigDecimal discountPercentage,
            Integer lowStockThreshold,
            String color,
            String size,
            String material,
            String fit,
            String fabric,
            String design,
            String productLength,
            String occasion,
            String specificationsJson,
            String returnPolicy,
            String deliveryInfo,
            Boolean featured,
            Boolean trending
    ) {}

    record CartRequest(
            @NotNull Long productId,
            @NotNull @Min(1) @Max(99) Integer quantity,
            Long variantId,
            String selectedColor,
            String selectedSize
    ) {
        CartRequest(Long productId, Integer quantity) {
            this(productId, quantity, null, null, null);
        }
    }

    record CheckoutRequest(
            @NotBlank String paymentMethod,
            @NotBlank @Size(max = 100) String shippingName,
            @NotBlank @Size(max = 20) String shippingPhone,
            @NotBlank @Size(max = 500) String shippingAddress,
            @Min(1) Long productId,
            @Min(1) @Max(99) Integer quantity,
            String shippingCity,
            String shippingState,
            String shippingPostalCode,
            String shippingCountry,
            String couponCode,
            Long variantId,
            String selectedColor,
            String selectedSize,
            String idempotencyKey
    ) {}

    record SellerOrderStatusRequest(@NotBlank String status) {}

    record CartView(
            Long cartItemId,
            Long productId,
            String name,
            BigDecimal price,
            Integer quantity,
            BigDecimal lineTotal,
            String imageUrl,
            Long sellerId,
            String sellerName,
            Integer availableStock,
            Long variantId,
            String selectedColor,
            String selectedSize
    ) {}

    record CheckoutLine(Product product, ProductVariant variant, Integer quantity,
                        BigDecimal unitPrice, String selectedColor, String selectedSize) {}

    record SellerOrderView(
            Long orderId,
            String orderNumber,
            String customerName,
            String productNames,
            List<SellerOrderLineView> items,
            Integer quantity,
            BigDecimal amount,
            BigDecimal commission,
            String status,
            boolean canManageStatus
    ) {}

    record SellerOrderLineView(
            String productName,
            Integer quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal
    ) {}

    record OrderDetailView(ShopOrder order, List<OrderItem> items) {}

    record SellerApprovalView(
            Long id,
            String fullName,
            String email,
            String shopName,
            String status
    ) {}

    record CustomerProductView(
            Long id,
            String name,
            String description,
            BigDecimal price,
            Integer stock,
            String imageUrl,
            String brand,
            Long categoryId,
            String sellerName,
            String shopName,
            BigDecimal originalPrice,
            BigDecimal discountPercentage,
            String color,
            String size,
            String material,
            String fit,
            String fabric,
            String design,
            String productLength,
            String occasion,
            String returnPolicy,
            String deliveryInfo,
            Boolean featured,
            Boolean trending,
            Long soldCount,
            BigDecimal ratingAvg,
            Integer reviewCount,
            Long sellerId,
            LocalDateTime createdAt
    ) {}

    // HEALTH CHECK

    @GetMapping("/health")
    Map<String, String> health() {
        return Map.of("status", "MivoraShop API is running");
    }

    // CUSTOMER PRODUCT SECTION

    @GetMapping("/products")
    List<CustomerProductView> getProducts(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String color,
            @RequestParam(required = false) String size,
            @RequestParam(required = false) BigDecimal minRating,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(required = false) Boolean featured,
            @RequestParam(required = false) Boolean trending,
            @RequestParam(required = false) Boolean discounted,
            @RequestParam(required = false, defaultValue = "newest") String sort) {
        String term = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        String brandFilter = brand == null ? "" : brand.trim().toLowerCase(Locale.ROOT);
        String colorFilter = color == null ? "" : color.trim().toLowerCase(Locale.ROOT);
        String sizeFilter = size == null ? "" : size.trim().toLowerCase(Locale.ROOT);

        List<Product> filtered = products.findByStatusOrderByCreatedAtDesc("ACTIVE").stream()
                .filter(p -> p.approvalStatus == null || "APPROVED".equalsIgnoreCase(p.approvalStatus))
                .filter(p -> categoryId == null || categoryId.equals(p.categoryId))
                .filter(p -> term.isEmpty()
                        || contains(p.name, term)
                        || contains(p.description, term)
                        || contains(p.brand, term)
                        || contains(p.material, term)
                        || contains(p.fabric, term))
                .filter(p -> brandFilter.isEmpty() || contains(p.brand, brandFilter))
                .filter(p -> minPrice == null || (p.price != null && p.price.compareTo(minPrice) >= 0))
                .filter(p -> maxPrice == null || (p.price != null && p.price.compareTo(maxPrice) <= 0))
                .filter(p -> colorFilter.isEmpty() || contains(p.color, colorFilter))
                .filter(p -> sizeFilter.isEmpty() || contains(p.size, sizeFilter))
                .filter(p -> minRating == null || (p.ratingAvg != null && p.ratingAvg.compareTo(minRating) >= 0))
                .filter(p -> !Boolean.TRUE.equals(inStock) || (p.stock != null && p.stock > 0))
                .filter(p -> !Boolean.TRUE.equals(featured) || Boolean.TRUE.equals(p.featured))
                .filter(p -> !Boolean.TRUE.equals(trending) || Boolean.TRUE.equals(p.trending))
                .filter(p -> !Boolean.TRUE.equals(discounted)
                        || (p.discountPercentage != null && p.discountPercentage.compareTo(BigDecimal.ZERO) > 0)
                        || (p.originalPrice != null && p.price != null && p.originalPrice.compareTo(p.price) > 0))
                .toList();

        List<Product> sorted = new ArrayList<>(filtered);
        switch (sort == null ? "newest" : sort.trim().toLowerCase(Locale.ROOT)) {
            case "price_asc" -> sorted.sort(Comparator.comparing(p -> p.price == null ? BigDecimal.ZERO : p.price));
            case "price_desc" -> sorted.sort(Comparator.comparing((Product p) -> p.price == null ? BigDecimal.ZERO : p.price).reversed());
            case "popular" -> sorted.sort(Comparator.comparing((Product p) -> p.soldCount == null ? 0L : p.soldCount)
                    .thenComparing(p -> p.viewCount == null ? 0L : p.viewCount).reversed());
            case "rating" -> sorted.sort(Comparator.comparing((Product p) -> p.ratingAvg == null ? BigDecimal.ZERO : p.ratingAvg).reversed());
            default -> { /* already newest first */ }
        }

        return sorted.stream().map(this::customerProductView).toList();
    }

    @GetMapping("/products/{id}")
    CustomerProductView getProduct(@PathVariable Long id) {
        Product product = products.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found"));

        if (!"ACTIVE".equals(product.status)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Product not available");
        }

        return customerProductView(product);
    }

    private CustomerProductView customerProductView(Product product) {
        AppUser seller = product.sellerId == null
                ? null : users.findById(product.sellerId).orElse(null);
        return new CustomerProductView(
                product.id,
                product.name,
                product.description,
                product.price,
                product.stock,
                product.imageUrl,
                product.brand,
                product.categoryId,
                seller == null ? "Marketplace seller" : seller.fullName,
                seller == null ? "" : seller.shopName,
                product.originalPrice,
                product.discountPercentage,
                product.color,
                product.size,
                product.material,
                product.fit,
                product.fabric,
                product.design,
                product.productLength,
                product.occasion,
                product.returnPolicy,
                product.deliveryInfo,
                Boolean.TRUE.equals(product.featured),
                Boolean.TRUE.equals(product.trending),
                product.soldCount == null ? 0L : product.soldCount,
                product.ratingAvg == null ? BigDecimal.ZERO : product.ratingAvg,
                product.reviewCount == null ? 0 : product.reviewCount,
                product.sellerId,
                product.createdAt);
    }

    private boolean contains(String value, String term) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(term);
    }

    @GetMapping("/categories")
    List<Category> getCategories() {
        return categories.findAll().stream()
                .filter(category -> !Boolean.FALSE.equals(category.active))
                .toList();
    }

    // SELLER PRODUCT SECTION

    @PostMapping("/seller/products")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    Product addProduct(
            @Valid @RequestBody ProductRequest request,
            HttpSession session) {

        AppUser seller = ApiSupport.requireApprovedSeller(session, users);

        Product product = new Product();
        copy(request, product);
        product.sellerId = seller.id;
        product.approvalStatus = platformSettings.isProductModerationEnabled() ? "PENDING" : "APPROVED";

        product = products.save(product);
        inventoryService.recordMovement(product, null, "INITIAL", product.stock, 0, product.stock, null, "Initial listing stock", seller.id);
        inventoryService.recordPriceChange(product, null, product.price, seller.id);
        auditService.log(seller, "PRODUCT_CREATED", "PRODUCT", product.id, "Created product: " + product.name);

        return product;
    }

    @PutMapping("/seller/products/{id}")
    @Transactional
    Product updateProduct(
            @PathVariable Long id,
            @Valid @RequestBody ProductRequest request,
            HttpSession session) {

        AppUser seller = ApiSupport.requireApprovedSeller(session, users);

        Product product = products.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found"));

        if (!seller.id.equals(product.sellerId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "You cannot update this product");
        }

        BigDecimal oldPrice = product.price;
        int oldStock = product.stock == null ? 0 : product.stock;
        copy(request, product);
        product = products.save(product);

        if (product.stock != oldStock) {
            inventoryService.recordMovement(product, null, "ADJUSTMENT",
                    product.stock - oldStock, oldStock, product.stock, null, "Stock updated via product edit", seller.id);
        }
        inventoryService.recordPriceChange(product, oldPrice, product.price, seller.id);
        auditService.log(seller, "PRODUCT_UPDATED", "PRODUCT", product.id, "Updated product: " + product.name);

        return product;
    }

    @DeleteMapping("/seller/products/{id}")
    Map<String, String> unpublishProduct(
            @PathVariable Long id,
            HttpSession session) {

        AppUser seller = ApiSupport.requireApprovedSeller(session, users);

        Product product = products.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found"));

        if (!seller.id.equals(product.sellerId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "You cannot update this product");
        }

        product.status = "INACTIVE";
        products.save(product);
        auditService.log(seller, "PRODUCT_UNPUBLISHED", "PRODUCT", product.id, "Unpublished product: " + product.name);

        return Map.of("message", "Product unpublished successfully");
    }

    private void copy(ProductRequest request, Product product) {

        product.name = request.name().trim();
        product.description = request.description();
        product.price = request.price();
        product.stock = request.stock();
        product.imageUrl = request.imageUrl();
        product.brand = request.brand();
        product.categoryId = request.categoryId();

        product.sku = request.sku();
        product.originalPrice = request.originalPrice();

        BigDecimal computedDiscount = request.discountPercentage();
        if ((computedDiscount == null || computedDiscount.compareTo(BigDecimal.ZERO) == 0)
                && request.originalPrice() != null
                && request.originalPrice().compareTo(request.price()) > 0) {
            computedDiscount = request.originalPrice().subtract(request.price())
                    .multiply(BigDecimal.valueOf(100))
                    .divide(request.originalPrice(), 2, RoundingMode.HALF_UP);
        }
        product.discountPercentage = computedDiscount == null ? BigDecimal.ZERO : computedDiscount;

        product.lowStockThreshold =
                request.lowStockThreshold() == null
                ? 5
                : request.lowStockThreshold();

        if (request.color() != null) product.color = request.color().trim();
        if (request.size() != null) product.size = request.size().trim();
        if (request.material() != null) product.material = request.material().trim();
        if (request.fit() != null) product.fit = request.fit().trim();
        if (request.fabric() != null) product.fabric = request.fabric().trim();
        if (request.design() != null) product.design = request.design().trim();
        if (request.productLength() != null) product.productLength = request.productLength().trim();
        if (request.occasion() != null) product.occasion = request.occasion().trim();
        if (request.specificationsJson() != null) product.specificationsJson = request.specificationsJson();
        if (request.returnPolicy() != null && !request.returnPolicy().isBlank()) product.returnPolicy = request.returnPolicy().trim();
        if (request.deliveryInfo() != null && !request.deliveryInfo().isBlank()) product.deliveryInfo = request.deliveryInfo().trim();
        if (request.featured() != null) product.featured = request.featured();
        if (request.trending() != null) product.trending = request.trending();

        product.status = "ACTIVE";
    }

    @GetMapping("/seller/products")
    List<Product> getSellerProducts(HttpSession session) {

        AppUser seller = ApiSupport.requireApprovedSeller(session, users);

        return products.findBySellerIdOrderByCreatedAtDesc(seller.id);
    }

    @GetMapping("/seller/products/{id}")
    Product getSellerProduct(
            @PathVariable Long id,
            HttpSession session) {

        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        Product product = products.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found"));

        if (!seller.id.equals(product.sellerId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "You cannot view this product");
        }

        return product;
    }

    // CUSTOMER CART SECTION

    @PostMapping("/cart/items")
    Object addToCart(
            @Valid @RequestBody CartRequest request,
            HttpSession session) {

        AppUser customer = ApiSupport.requireRole(
                session, users, "CUSTOMER");

        Product product = products.findById(request.productId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found"));

        if (!"ACTIVE".equals(product.status)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Product is unavailable");
        }

        int stockAvailable = product.stock == null ? 0 : product.stock;
        if (request.variantId() != null) {
            ProductVariant v = variants.findById(request.variantId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product variant not found"));
            if (!product.id.equals(v.productId) || !Boolean.TRUE.equals(v.active)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Variant is unavailable");
            }
            stockAvailable = v.stock == null ? 0 : v.stock;
        }

        if (stockAvailable < request.quantity()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Insufficient stock");
        }

        var existing = carts.findByCustomerIdAndProductId(
                customer.id, product.id);

        CartItem item;

        if (existing.isPresent()) {
            item = existing.get();
            int newQuantity = item.quantity + request.quantity();

            if (newQuantity > stockAvailable) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Insufficient stock");
            }

            item.quantity = newQuantity;
            if (request.variantId() != null) item.variantId = request.variantId();
            if (request.selectedColor() != null) item.selectedColor = request.selectedColor();
            if (request.selectedSize() != null) item.selectedSize = request.selectedSize();

        } else {
            item = new CartItem();
            item.customerId = customer.id;
            item.productId = product.id;
            item.quantity = request.quantity();
            item.variantId = request.variantId();
            item.selectedColor = request.selectedColor();
            item.selectedSize = request.selectedSize();
        }

        return carts.save(item);
    }

    @GetMapping("/cart")
    List<CartView> getCart(HttpSession session) {

        AppUser customer = ApiSupport.requireRole(
                session, users, "CUSTOMER");

        List<CartView> result = new ArrayList<>();
        for (CartItem item : carts.findByCustomerId(customer.id)) {
            Product product = products.findById(item.productId)
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND,
                            "A product in your cart is no longer available"));
            BigDecimal unitPrice = product.price;
            int availableStock = product.stock == null ? 0 : product.stock;
            String img = product.imageUrl;
            if (item.variantId != null) {
                var vOpt = variants.findById(item.variantId);
                if (vOpt.isPresent()) {
                    ProductVariant v = vOpt.get();
                    if (v.price != null) unitPrice = v.price;
                    availableStock = v.stock == null ? 0 : v.stock;
                    if (v.imageUrl != null && !v.imageUrl.isBlank()) img = v.imageUrl;
                }
            }
            AppUser seller = product.sellerId == null ? null : users.findById(product.sellerId).orElse(null);
            result.add(new CartView(
                    item.id,
                    product.id,
                    product.name,
                    unitPrice,
                    item.quantity,
                    unitPrice.multiply(BigDecimal.valueOf(item.quantity)),
                    img,
                    product.sellerId,
                    seller == null ? "Marketplace seller" : (seller.shopName != null ? seller.shopName : seller.fullName),
                    availableStock,
                    item.variantId,
                    item.selectedColor,
                    item.selectedSize));
        }
        return result;
    }

    @DeleteMapping("/cart/items/{id}")
    Map<String, String> removeCartItem(
            @PathVariable Long id,
            HttpSession session) {

        AppUser customer = ApiSupport.requireRole(
                session, users, "CUSTOMER");

        CartItem item = carts.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Cart item not found"));

        if (!customer.id.equals(item.customerId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Not your cart item");
        }

        carts.delete(item);

        return Map.of("message", "Cart item removed");
    }

    @PutMapping("/cart/items/{id}")
    CartView updateCartItem(
            @PathVariable Long id,
            @Valid @RequestBody CartRequest request,
            HttpSession session) {
        AppUser customer = ApiSupport.requireRole(
                session, users, "CUSTOMER");
        CartItem item = carts.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Cart item not found"));
        if (!customer.id.equals(item.customerId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Not your cart item");
        }
        if (!item.productId.equals(request.productId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Cart product cannot be changed");
        }
        Product product = products.findById(item.productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found"));
        if (!"ACTIVE".equals(product.status)
                || product.stock == null
                || product.stock < request.quantity()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Product unavailable or insufficient stock");
        }
        item.quantity = request.quantity();
        if (request.selectedColor() != null) item.selectedColor = request.selectedColor();
        if (request.selectedSize() != null) item.selectedSize = request.selectedSize();
        carts.save(item);
        AppUser seller = product.sellerId == null ? null : users.findById(product.sellerId).orElse(null);
        return new CartView(item.id, product.id, product.name, product.price,
                item.quantity,
                product.price.multiply(BigDecimal.valueOf(item.quantity)),
                product.imageUrl,
                product.sellerId,
                seller == null ? "Marketplace seller" : (seller.shopName != null ? seller.shopName : seller.fullName),
                product.stock,
                item.variantId,
                item.selectedColor,
                item.selectedSize);
    }

    // CHECKOUT SECTION (Transactional + Pessimistic Lock + Multi-Vendor Sub-Order Splitting)

    @PostMapping("/orders/checkout")
    @Transactional
    Object checkout(
            @Valid @RequestBody CheckoutRequest request,
            HttpSession session) {

        AppUser customer = ApiSupport.requireRole(
                session, users, "CUSTOMER");

        // Idempotency protection for duplicate checkout submissions
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()) {
            var existingPayment = payments.findByIdempotencyKey(request.idempotencyKey().trim());
            if (existingPayment.isPresent() && customer.id.equals(existingPayment.get().customerId)) {
                var existingOrder = orders.findById(existingPayment.get().orderId);
                if (existingOrder.isPresent()) return existingOrder.get();
            }
        }

        String paymentMethod = request.paymentMethod().trim().toUpperCase(Locale.ROOT);

        if (!List.of("COD", "SIMULATED_ONLINE", "UPI_QR", "DYNAMIC_UPI_QR", "SANDBOX_GATEWAY").contains(paymentMethod)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Unsupported payment method");
        }

        List<CartItem> cartItems = request.productId() == null
                ? carts.findByCustomerId(customer.id)
                : List.of();
        if ((request.productId() == null) != (request.quantity() == null)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Product and quantity must be provided together");
        }
        if (request.productId() == null && cartItems.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Your cart is empty");
        }

        BigDecimal subtotal = BigDecimal.ZERO;
        List<CheckoutLine> checkoutLines = new ArrayList<>();

        if (request.productId() != null) {
            Product product = products.findByIdForUpdate(request.productId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Product not found"));
            ProductVariant variant = null;
            BigDecimal unitPrice = product.price;
            int available = product.stock == null ? 0 : product.stock;
            if (request.variantId() != null) {
                variant = variants.findByIdForUpdate(request.variantId())
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Variant not found"));
                if (!product.id.equals(variant.productId) || !Boolean.TRUE.equals(variant.active)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Variant is unavailable");
                }
                if (variant.price != null) unitPrice = variant.price;
                available = variant.stock == null ? 0 : variant.stock;
            }
            if (!"ACTIVE".equals(product.status) || available < request.quantity()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Product unavailable or insufficient stock: " + product.name);
            }
            subtotal = subtotal.add(unitPrice.multiply(BigDecimal.valueOf(request.quantity())));
            checkoutLines.add(new CheckoutLine(product, variant, request.quantity(), unitPrice,
                    request.selectedColor(), request.selectedSize()));
        } else {
            for (CartItem cartItem : cartItems) {
                Product product = products.findByIdForUpdate(cartItem.productId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Product not found"));
                ProductVariant variant = null;
                BigDecimal unitPrice = product.price;
                int available = product.stock == null ? 0 : product.stock;
                if (cartItem.variantId != null) {
                    variant = variants.findByIdForUpdate(cartItem.variantId).orElse(null);
                    if (variant != null && Boolean.TRUE.equals(variant.active)) {
                        if (variant.price != null) unitPrice = variant.price;
                        available = variant.stock == null ? 0 : variant.stock;
                    }
                }
                if (!"ACTIVE".equals(product.status) || available < cartItem.quantity) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Product unavailable or insufficient stock: " + product.name);
                }
                subtotal = subtotal.add(unitPrice.multiply(BigDecimal.valueOf(cartItem.quantity)));
                checkoutLines.add(new CheckoutLine(product, variant, cartItem.quantity, unitPrice,
                        cartItem.selectedColor, cartItem.selectedSize));
            }
        }

        // Coupon validation
        CouponService.CouponResult couponResult = couponService.validateAndCompute(request.couponCode(), subtotal);
        Coupon appliedCoupon = couponResult.coupon();
        BigDecimal discountAmount = couponResult.discountAmount();
        BigDecimal afterDiscount = subtotal.subtract(discountAmount).max(BigDecimal.ZERO);
        BigDecimal deliveryCharge = BigDecimal.ZERO;
        // Preserve exact checkout total for backwards compatibility when no coupon is used;
        // apply platform delivery rules only when coupon/explicit shippingCity checkout flow is invoked
        if (request.shippingCity() != null && !request.shippingCity().isBlank()) {
            deliveryCharge = platformSettings.calculateDeliveryCharge(afterDiscount);
        }
        BigDecimal total = afterDiscount.add(deliveryCharge);

        ShopOrder order = new ShopOrder();
        order.customerId = customer.id;
        order.customerName = customer.fullName;
        order.subtotalAmount = subtotal;
        order.discountAmount = discountAmount;
        order.deliveryCharge = deliveryCharge;
        order.couponCode = appliedCoupon == null ? null : appliedCoupon.code;
        order.totalAmount = total;
        order.shippingName = request.shippingName().trim();
        order.shippingPhone = request.shippingPhone().trim();
        order.shippingAddress = request.shippingAddress().trim();
        order.shippingCity = request.shippingCity() == null ? null : request.shippingCity().trim();
        order.shippingState = request.shippingState() == null ? null : request.shippingState().trim();
        order.shippingPostalCode = request.shippingPostalCode() == null ? null : request.shippingPostalCode().trim();
        order.shippingCountry = (request.shippingCountry() == null || request.shippingCountry().isBlank())
                ? "India" : request.shippingCountry().trim();

        customer.deliveryAddress = order.shippingAddress;
        if (order.shippingCity != null && !order.shippingCity.isBlank()) customer.city = order.shippingCity;
        if (order.shippingState != null && !order.shippingState.isBlank()) customer.state = order.shippingState;
        users.save(customer);

        order.paymentMethod = paymentMethod;
        switch (paymentMethod) {
            case "COD" -> {
                order.paymentStatus = "PENDING";
                order.status = "PLACED";
            }
            case "SIMULATED_ONLINE" -> {
                order.paymentStatus = "SIMULATED_PAID";
                order.status = "PLACED";
            }
            case "UPI_QR" -> {
                // Never falsely mark paid until verified
                order.paymentStatus = "AWAITING_VERIFICATION";
                order.status = "PAYMENT_PENDING";
            }
            case "DYNAMIC_UPI_QR", "SANDBOX_GATEWAY" -> {
                // Starts PENDING until trusted server-side webhook / signature verification
                order.paymentStatus = "PENDING";
                order.status = "PAYMENT_PENDING";
            }
        }

        order = orders.save(order);
        order.orderNumber = "MV-" + String.format("%08d", order.id);
        order.commissionAmount = BigDecimal.ZERO;

        // Multi-vendor splitting: group lines by sellerId
        Map<Long, List<CheckoutLine>> linesBySeller = new LinkedHashMap<>();
        for (CheckoutLine line : checkoutLines) {
            Long sid = line.product().sellerId == null ? 0L : line.product().sellerId;
            linesBySeller.computeIfAbsent(sid, k -> new ArrayList<>()).add(line);
        }

        int subSeq = 1;
        for (var entry : linesBySeller.entrySet()) {
            Long sellerId = entry.getKey();
            List<CheckoutLine> sellerLines = entry.getValue();

            BigDecimal sellerRate = commissionPolicy.rate();
            if (sellerId > 0) {
                var spOpt = sellerProfiles.findByUserId(sellerId);
                if (spOpt.isPresent() && spOpt.get().commissionRateOverride != null) {
                    sellerRate = spOpt.get().commissionRateOverride;
                }
            }

            SellerSubOrder subOrder = new SellerSubOrder();
            subOrder.orderId = order.id;
            subOrder.orderNumber = order.orderNumber;
            subOrder.subOrderNumber = order.orderNumber + "-S" + subSeq++;
            subOrder.sellerId = sellerId;
            subOrder.customerId = customer.id;
            subOrder.commissionRate = sellerRate;
            subOrder.status = "PAYMENT_PENDING".equals(order.status) ? "PAYMENT_PENDING" : "PENDING";
            subOrder.shippingCity = order.shippingCity;
            subOrder.shippingState = order.shippingState;
            subOrder.estimatedDelivery = LocalDateTime.now().plusDays(5);
            subOrder = subOrders.save(subOrder);

            BigDecimal subSubtotal = BigDecimal.ZERO;
            BigDecimal subCommission = BigDecimal.ZERO;

            for (CheckoutLine line : sellerLines) {
                Product product = line.product();
                OrderItem orderItem = new OrderItem();

                orderItem.orderId = order.id;
                orderItem.subOrderId = subOrder.id;
                orderItem.productId = product.id;
                orderItem.variantId = line.variant() == null ? null : line.variant().id;
                orderItem.sellerId = product.sellerId;
                orderItem.productName = product.name;
                orderItem.selectedColor = line.selectedColor();
                orderItem.selectedSize = line.selectedSize();
                orderItem.unitPrice = line.unitPrice();
                orderItem.quantity = line.quantity();
                orderItem.lineTotal = line.unitPrice().multiply(BigDecimal.valueOf(line.quantity()));
                orderItem.commissionRate = sellerRate;
                orderItem.commissionAmount = sellerRate.compareTo(commissionPolicy.rate()) == 0
                        ? commissionPolicy.amountFor(orderItem.lineTotal)
                        : orderItem.lineTotal.multiply(sellerRate).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
                orderItem.sellerNetAmount = orderItem.lineTotal.subtract(orderItem.commissionAmount);
                orderItem.fulfillmentStatus = subOrder.status;

                subSubtotal = subSubtotal.add(orderItem.lineTotal);
                subCommission = subCommission.add(orderItem.commissionAmount);
                order.commissionAmount = order.commissionAmount.add(orderItem.commissionAmount);

                orderItems.save(orderItem);

                // Atomic stock update + inventory ledger
                int stockBefore = product.stock == null ? 0 : product.stock;
                product.stock = Math.max(0, stockBefore - line.quantity());
                product.soldCount = (product.soldCount == null ? 0L : product.soldCount) + line.quantity();
                products.save(product);
                if (line.variant() != null) {
                    ProductVariant v = line.variant();
                    v.stock = Math.max(0, (v.stock == null ? 0 : v.stock) - line.quantity());
                    variants.save(v);
                }
                inventoryService.recordMovement(product,
                        line.variant() == null ? null : line.variant().id,
                        "SALE", -line.quantity(), stockBefore, product.stock,
                        order.orderNumber, "Order placed", customer.id);
            }

            subOrder.subtotalAmount = subSubtotal;
            subOrder.commissionAmount = subCommission;
            subOrder.sellerEarnings = subSubtotal.subtract(subCommission);
            subOrders.save(subOrder);

            if (sellerId > 0) {
                notificationService.notifyUser(sellerId, "NEW_ORDER",
                        "New order " + subOrder.subOrderNumber,
                        "You received an order worth ₹" + subSubtotal + " (" + sellerLines.size() + " item line(s)).",
                        "/seller.html#orders");
            }
        }

        // Create payment record & immutable transaction ledger entry
        Payment payment = new Payment();
        payment.orderId = order.id;
        payment.orderNumber = order.orderNumber;
        payment.customerId = customer.id;
        payment.method = paymentMethod;
        payment.amount = total;
        payment.status = order.paymentStatus;
        payment.idempotencyKey = (request.idempotencyKey() == null || request.idempotencyKey().isBlank())
                ? null : request.idempotencyKey().trim();
        if ("UPI_QR".equals(paymentMethod)) {
            payment.gatewayName = "UPI_QR_MANUAL_VERIFICATION";
            payment.qrImageUrl = platformSettings.get(PlatformSettingService.UPI_QR_IMAGE_URL, "/upi-qr-placeholder.svg");
        } else if ("DYNAMIC_UPI_QR".equals(paymentMethod)) {
            payment.gatewayName = "MIVORA_DYNAMIC_UPI_SANDBOX";
            payment.gatewayOrderId = "DQR-" + order.orderNumber;
            payment.qrImageUrl = "/api/payments/dynamic-qr/" + order.id + "/qr.svg";
        } else if ("SANDBOX_GATEWAY".equals(paymentMethod)) {
            payment.gatewayName = "MIVORA_SANDBOX";
            payment.gatewayOrderId = "SBX-" + order.orderNumber;
        } else {
            payment.gatewayName = paymentMethod;
        }
        payment = payments.save(payment);

        paymentTransactions.save(new PaymentTransaction(
                payment.id, order.id, "INITIATE", total, payment.status,
                payment.gatewayOrderId != null ? payment.gatewayOrderId : order.orderNumber,
                "Payment initiated via " + paymentMethod));

        couponService.markUsed(appliedCoupon);
        orders.save(order);
        carts.deleteAll(cartItems);

        timelineEvents.save(new OrderTimelineEvent(order.id, null, order.status,
                "Order placed via " + paymentMethod + " (" + order.paymentStatus + ")",
                "CUSTOMER", customer.fullName));
        notificationService.notifyUser(customer.id, "ORDER_PLACED",
                "Order " + order.orderNumber + " created",
                "Total: ₹" + total + " · Payment status: " + order.paymentStatus,
                "/orders.html");
        auditService.log(customer, "ORDER_CREATED", "ORDER", order.id,
                order.orderNumber + " total=" + total + " method=" + paymentMethod);

        return order;
    }

    // CUSTOMER ORDER HISTORY

    @GetMapping("/orders/my-orders")
    List<ShopOrder> getMyOrders(HttpSession session) {

        AppUser customer = ApiSupport.requireRole(
                session, users, "CUSTOMER");

        return orders.findByCustomerIdOrderByCreatedAtDesc(customer.id);
    }

    @GetMapping("/orders/my-orders/{id}")
    OrderDetailView getMyOrder(
            @PathVariable Long id,
            HttpSession session) {
        AppUser customer = ApiSupport.requireRole(
                session, users, "CUSTOMER");
        ShopOrder order = orders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Order not found"));
        if (!customer.id.equals(order.customerId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "This order does not belong to you");
        }
        return new OrderDetailView(order, orderItems.findByOrderId(order.id));
    }

    // SELLER ORDER HISTORY (privacy-safe: never exposes customer email, phone or street address!)

    @GetMapping("/seller/orders")
    List<SellerOrderView> getSellerOrders(HttpSession session) {

        AppUser seller = ApiSupport.requireApprovedSeller(session, users);

        List<OrderItem> items = orderItems.findBySellerId(seller.id);
        List<Long> orderIds = items.stream()
                .map(item -> item.orderId)
                .distinct()
                .toList();
        if (orderIds.isEmpty()) return List.of();

        Map<Long, ShopOrder> ordersById = orders.findAllById(orderIds)
                .stream()
                .collect(Collectors.toMap(order -> order.id, order -> order));
        Map<Long, List<OrderItem>> sellerItemsByOrderId = items.stream()
                .collect(Collectors.groupingBy(item -> item.orderId));
        Map<Long, List<OrderItem>> allItemsByOrderId =
                orderItems.findByOrderIdIn(orderIds).stream()
                        .collect(Collectors.groupingBy(item -> item.orderId));

        return orderIds.stream()
                .map(orderId -> {
                    ShopOrder order = ordersById.get(orderId);
                    List<OrderItem> sellerItems = sellerItemsByOrderId.get(orderId);
                    List<OrderItem> allItems = allItemsByOrderId.getOrDefault(orderId, List.of());
                    return new SellerOrderView(
                            orderId,
                            order == null ? "" : order.orderNumber,
                            order == null ? "" : order.customerName,
                            sellerItems.stream()
                                    .map(item -> item.productName)
                                    .distinct()
                                    .collect(Collectors.joining(", ")),
                            sellerItems.stream()
                                    .map(item -> new SellerOrderLineView(
                                            item.productName,
                                            item.quantity,
                                            item.unitPrice,
                                            item.lineTotal))
                                    .toList(),
                            sellerItems.stream().mapToInt(item -> item.quantity).sum(),
                            sellerItems.stream()
                                    .map(item -> item.lineTotal)
                                    .reduce(BigDecimal.ZERO, BigDecimal::add),
                            sellerItems.stream()
                                    .map(item -> item.commissionAmount == null
                                            ? BigDecimal.ZERO : item.commissionAmount)
                                    .reduce(BigDecimal.ZERO, BigDecimal::add),
                            order == null ? "" : order.status,
                            order != null && !allItems.isEmpty()
                                    && allItems.stream().allMatch(
                                            item -> seller.id.equals(item.sellerId)));
                })
                .toList();
    }

    @PutMapping("/seller/orders/{id}/status")
    Map<String, String> updateSellerOrderStatus(
            @PathVariable Long id,
            @Valid @RequestBody SellerOrderStatusRequest request,
            HttpSession session) {

        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!List.of("PROCESSING", "SHIPPED", "DELIVERED").contains(status)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Unsupported seller order status");
        }

        ShopOrder order = orders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Order not found"));
        List<OrderItem> items = orderItems.findByOrderId(id);
        if (items.isEmpty()
                || items.stream().anyMatch(item -> !seller.id.equals(item.sellerId))) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You can only update orders containing products from your shop");
        }

        String nextStatus = switch (order.status) {
            case "PLACED" -> "PROCESSING";
            case "PROCESSING" -> "SHIPPED";
            case "SHIPPED" -> "DELIVERED";
            default -> null;
        };
        if (nextStatus == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "This order cannot be advanced further");
        }
        if (!status.equals(nextStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Order must advance to " + nextStatus);
        }

        order.status = status;
        orders.save(order);

        subOrders.findByOrderIdAndSellerId(order.id, seller.id).ifPresent(so -> {
            so.status = status;
            so.updatedAt = LocalDateTime.now();
            subOrders.save(so);
        });
        timelineEvents.save(new OrderTimelineEvent(order.id, null, status,
                "Order status updated to " + status + " by seller", "SELLER", seller.fullName));
        notificationService.notifyUser(order.customerId, "ORDER_STATUS",
                "Order " + order.orderNumber + " is " + status,
                "Your order status has been updated to " + status + ".",
                "/orders.html");
        auditService.log(seller, "ORDER_STATUS_UPDATED", "ORDER", order.id, "Status -> " + status);

        return Map.of("message", "Order status updated");
    }

    // ADMIN SELLER APPROVAL

    @GetMapping("/admin/sellers/pending")
    List<SellerApprovalView> getPendingSellers(HttpSession session) {

        ApiSupport.requireRole(session, users, "ADMIN");

        return users.findByRoleAndStatus("SELLER", "PENDING").stream()
                .map(seller -> new SellerApprovalView(
                        seller.id,
                        seller.fullName,
                        seller.email,
                        seller.shopName,
                        seller.status))
                .toList();
    }

    @PostMapping("/admin/sellers/{id}/approve")
    Map<String, String> approveSeller(
            @PathVariable Long id,
            HttpSession session) {

        AppUser admin = ApiSupport.requireRole(session, users, "ADMIN");

        AppUser seller = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Seller not found"));

        if (!"SELLER".equals(seller.role)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "User is not a seller");
        }

        seller.status = "APPROVED";
        users.save(seller);
        sellerProfiles.findByUserId(seller.id).ifPresent(sp -> {
            sp.approvalStatus = "APPROVED";
            sp.updatedAt = LocalDateTime.now();
            sellerProfiles.save(sp);
        });
        auditService.log(admin, "SELLER_APPROVED", "USER", seller.id, "Approved seller: " + seller.email);
        notificationService.notifyUser(seller.id, "SELLER_APPROVED",
                "Your seller account is approved!",
                "You can now sign in and publish products on MivoraShop.",
                "/seller.html");

        return Map.of("message", "Seller approved successfully");
    }

    // ADMIN ORDER SECTION

    @GetMapping("/admin/orders")
    List<ShopOrder> getAllOrders(HttpSession session) {

        ApiSupport.requireRole(session, users, "ADMIN");

        return orders.findAll();
    }

}
