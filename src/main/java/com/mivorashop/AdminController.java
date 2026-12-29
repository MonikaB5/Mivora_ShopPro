package com.mivorashop;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserRepository users;
    private final ProductRepository products;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final CategoryRepository categories;
    private final CommissionPolicy commissionPolicy;
    private final com.mivorashop.repository.SellerProfileRepository sellerProfiles;
    private final com.mivorashop.service.AuditService auditService;

    public AdminController(
            UserRepository users,
            ProductRepository products,
            OrderRepository orders,
            OrderItemRepository orderItems,
            CategoryRepository categories,
            CommissionPolicy commissionPolicy,
            com.mivorashop.repository.SellerProfileRepository sellerProfiles,
            com.mivorashop.service.AuditService auditService) {
        this.users = users;
        this.products = products;
        this.orders = orders;
        this.orderItems = orderItems;
        this.categories = categories;
        this.commissionPolicy = commissionPolicy;
        this.sellerProfiles = sellerProfiles;
        this.auditService = auditService;
    }

    record CustomerView(
            Long id,
            String fullName,
            String email,
            String phone,
            long totalOrders,
            String status
    ) {}

    record SellerView(
            Long id,
            String fullName,
            String email,
            String shopName,
            String status
    ) {}

    record StatusRequest(@NotBlank String status) {}

    record CategoryRequest(
            @NotBlank @Size(max = 100) String name,
            @Size(max = 500) String description) {}

    record OrderStatusRequest(@NotBlank String status) {}

    @GetMapping("/dashboard")
    public ResponseEntity<?> dashboard(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");

        BigDecimal totalRevenue = orders.findAll().stream()
                .map(order -> order.totalAmount == null
                        ? BigDecimal.ZERO : order.totalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<OrderItem> soldItems = orderItems.findAll();
        BigDecimal totalCommission = soldItems.stream()
                .map(this::commissionAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long productsSold = soldItems.stream()
                .mapToLong(item -> item.quantity == null ? 0 : item.quantity)
                .sum();
        long customersWithOrders = users.findByRole("CUSTOMER").stream()
                .filter(customer -> orders.countByCustomerId(customer.id) > 0)
                .count();

        return ResponseEntity.ok(Map.of(
                "totalCustomers", users.countByRole("CUSTOMER"),
                "totalSellers", users.countByRole("SELLER"),
                "totalProducts", products.count(),
                "totalOrders", orders.count(),
                "totalRevenue", totalRevenue,
                "productsSold", productsSold,
                "totalCommission", totalCommission,
                "commissionRate", commissionPolicy.rate(),
                "customersWithOrders", customersWithOrders,
                "pendingSellers", users.countByRoleAndStatus("SELLER", "PENDING")
        ));
    }

    @GetMapping("/customers")
    public List<CustomerView> customers(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return users.findByRole("CUSTOMER").stream()
                .map(user -> new CustomerView(
                        user.id,
                        user.fullName,
                        user.email,
                        user.phone,
                        orders.countByCustomerId(user.id),
                        user.status))
                .toList();
    }

    @PutMapping("/customers/{id}/status")
    public Map<String, String> updateCustomerStatus(
            @PathVariable Long id,
            @Valid @RequestBody StatusRequest request,
            HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");

        String status = request.status().toUpperCase();
        if (!status.equals("ACTIVE") && !status.equals("BLOCKED")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Customer status must be ACTIVE or BLOCKED");
        }

        AppUser customer = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Customer not found"));
        if (!"CUSTOMER".equals(customer.role)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "User is not a customer");
        }

        customer.status = status;
        users.save(customer);
        return Map.of("message", "Customer status updated");
    }

    @GetMapping("/sellers")
    public List<SellerView> sellers(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return users.findByRole("SELLER").stream()
                .map(seller -> new SellerView(
                        seller.id,
                        seller.fullName,
                        seller.email,
                        seller.shopName,
                        seller.status))
                .toList();
    }

    @GetMapping("/products")
    public List<Product> products(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return products.findAll();
    }

    @PutMapping("/products/{id}/status")
    public Map<String, String> updateProductStatus(
            @PathVariable Long id,
            @Valid @RequestBody StatusRequest request,
            HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        String status = request.status().toUpperCase(Locale.ROOT);
        if (!status.equals("ACTIVE") && !status.equals("INACTIVE")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Product status must be ACTIVE or INACTIVE");
        }
        Product product = products.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product not found"));
        product.status = status;
        products.save(product);
        return Map.of("message", "Product status updated");
    }

    @GetMapping("/categories")
    public List<Category> categories(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return categories.findAll();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public Category createCategory(
            @Valid @RequestBody CategoryRequest request,
            HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        String name = request.name().trim();
        if (categories.findByNameIgnoreCase(name).isPresent()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Category already exists");
        }
        return categories.save(new Category(name, request.description()));
    }

    @PutMapping("/categories/{id}")
    public Category updateCategory(
            @PathVariable Long id,
            @Valid @RequestBody CategoryRequest request,
            HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        Category category = categories.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Category not found"));
        String name = request.name().trim();
        categories.findByNameIgnoreCase(name)
                .filter(existing -> !existing.id.equals(id))
                .ifPresent(existing -> {
                    throw new ResponseStatusException(
                            HttpStatus.CONFLICT, "Category already exists");
                });
        category.name = name;
        category.description = request.description();
        return categories.save(category);
    }

    @DeleteMapping("/categories/{id}")
    public Map<String, String> deleteCategory(
            @PathVariable Long id,
            HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        Category category = categories.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Category not found"));
        if (products.countByCategoryId(id) > 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Category is assigned to products and cannot be deleted");
        }
        categories.delete(category);
        return Map.of("message", "Category deleted");
    }

    @PutMapping("/sellers/{id}/status")
    public Map<String, String> updateSellerStatus(
            @PathVariable Long id,
            @Valid @RequestBody StatusRequest request,
            HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        String status = request.status().toUpperCase();
        if (!status.equals("APPROVED")
                && !status.equals("PENDING")
                && !status.equals("REJECTED")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Seller status must be APPROVED, PENDING or REJECTED");
        }
        AppUser seller = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Seller not found"));
        if (!"SELLER".equals(seller.role)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "User is not a seller");
        }
        seller.status = status;
        users.save(seller);
        sellerProfiles.findByUserId(seller.id).ifPresent(sp -> {
            sp.approvalStatus = status;
            sp.updatedAt = java.time.LocalDateTime.now();
            sellerProfiles.save(sp);
        });
        auditService.log(ApiSupport.current(session, users), "SELLER_STATUS_" + status, "USER", seller.id,
                "Updated seller " + seller.email + " to " + status);
        return Map.of("message", "Seller status updated");
    }

    @GetMapping("/reports/sellers")
    public List<Map<String, Object>> sellerSales(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");

        return orderItems.findAll().stream()
                .collect(Collectors.groupingBy(item -> item.sellerId))
                .entrySet().stream()
                .map(entry -> {
                    List<OrderItem> items = entry.getValue();
                    BigDecimal sales = items.stream()
                            .map(item -> item.lineTotal == null
                                    ? BigDecimal.ZERO : item.lineTotal)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    BigDecimal commission = items.stream()
                            .map(this::commissionAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    long orderCount = items.stream()
                            .map(item -> item.orderId)
                            .distinct()
                            .count();
                    int productsSold = items.stream()
                            .mapToInt(item -> item.quantity == null
                                    ? 0 : item.quantity)
                            .sum();
                    AppUser seller = users.findById(entry.getKey()).orElse(null);

                    return Map.<String, Object>of(
                            "sellerName", seller == null
                                    ? "Unknown seller" : seller.fullName,
                            "totalOrders", orderCount,
                            "productsSold", productsSold,
                            "totalSales", sales,
                            "commission", commission,
                            "netEarnings", sales.subtract(commission));
                })
                .toList();
    }

    @GetMapping("/reports/customers")
    public List<Map<String, Object>> customerPurchases(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return users.findByRole("CUSTOMER").stream()
                .map(customer -> {
                    List<ShopOrder> customerOrders =
                            orders.findByCustomerIdOrderByCreatedAtDesc(customer.id);
                    BigDecimal spent = customerOrders.stream()
                            .map(order -> order.totalAmount == null
                                    ? BigDecimal.ZERO : order.totalAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    return Map.<String, Object>of(
                            "customerId", customer.id,
                            "customerName", customer.fullName,
                            "email", customer.email,
                            "orders", customerOrders.size(),
                            "totalSpent", spent);
                })
                .toList();
    }

    @GetMapping("/transactions/recent")
    public List<ShopOrder> recentTransactions(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return orders.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream()
                .limit(10)
                .toList();
    }

    @PutMapping("/orders/{id}/status")
    public Map<String, String> updateOrderStatus(
            @PathVariable Long id,
            @Valid @RequestBody OrderStatusRequest request,
            HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!List.of("PLACED", "PROCESSING", "SHIPPED", "DELIVERED", "CANCELLED")
                .contains(status)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Unsupported order status");
        }
        ShopOrder order = orders.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Order not found"));
        order.status = status;
        orders.save(order);
        return Map.of("message", "Order status updated");
    }

    private BigDecimal commissionAmount(OrderItem item) {
        return item.commissionAmount == null
                ? BigDecimal.ZERO : item.commissionAmount;
    }
}
