package com.mivorashop;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpSession;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/seller")
public class SellerController {

    private final ProductRepository productRepository;
    private final UserRepository users;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final CommissionPolicy commissionPolicy;

    public SellerController(
            ProductRepository productRepository,
            UserRepository users,
            OrderRepository orders,
            OrderItemRepository orderItems,
            CommissionPolicy commissionPolicy) {
        this.productRepository = productRepository;
        this.users = users;
        this.orders = orders;
        this.orderItems = orderItems;
        this.commissionPolicy = commissionPolicy;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<?> dashboard(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        List<Product> products =
                productRepository.findBySellerIdOrderByCreatedAtDesc(seller.id);
        List<OrderItem> items = orderItems.findBySellerId(seller.id);
        Map<Long, ShopOrder> sellerOrders = loadOrders(items);

        long activeProducts = products.stream()
                .filter(product -> "ACTIVE".equals(product.status))
                .count();
        long outOfStock = products.stream()
                .filter(product -> product.stock == null || product.stock == 0)
                .count();
        long lowStock = products.stream()
                .filter(product -> product.stock != null
                        && product.stock > 0
                        && product.stock <= (product.lowStockThreshold == null
                                ? 5 : product.lowStockThreshold))
                .count();
        long pendingOrders = sellerOrders.values().stream()
                .filter(order -> "PLACED".equals(order.status))
                .count();
        BigDecimal totalSales = sumSales(items, sellerOrders);
        BigDecimal commission = sumCommission(items, sellerOrders);
        long productsSold = items.stream()
                .filter(item -> isSale(item, sellerOrders))
                .mapToLong(item -> item.quantity == null ? 0 : item.quantity)
                .sum();

        Map<String, Object> shop = new LinkedHashMap<>();
        shop.put("shopName", seller.shopName);
        shop.put("ownerName", seller.fullName);
        shop.put("shopAddress", seller.shopAddress);
        shop.put("approvalStatus", seller.status);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalProducts", products.size());
        result.put("activeProducts", activeProducts);
        result.put("outOfStock", outOfStock);
        result.put("lowStock", lowStock);
        result.put("totalOrders", sellerOrders.size());
        result.put("productsSold", productsSold);
        result.put("pendingOrders", pendingOrders);
        result.put("totalSales", totalSales);
        result.put("commission", commission);
        result.put("commissionRate", commissionPolicy.rate());
        result.put("netEarnings", totalSales.subtract(commission));
        result.put("shop", shop);

        return ResponseEntity.ok(result);
    }

    @GetMapping("/reports/sales")
    public Map<String, BigDecimal> salesReport(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        List<OrderItem> items = orderItems.findBySellerId(seller.id);
        Map<Long, ShopOrder> sellerOrders = loadOrders(items);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime today = LocalDate.now().atStartOfDay();
        LocalDateTime week = now.minusDays(7);
        LocalDateTime month = now.minusDays(30);

        return Map.of(
                "todaySales", sumSalesSince(items, sellerOrders, today),
                "weeklySales", sumSalesSince(items, sellerOrders, week),
                "monthlySales", sumSalesSince(items, sellerOrders, month),
                "totalSales", sumSales(items, sellerOrders),
                "commission", sumCommission(items, sellerOrders),
                "netEarnings", sumSales(items, sellerOrders)
                        .subtract(sumCommission(items, sellerOrders)));
    }

    private Map<Long, ShopOrder> loadOrders(List<OrderItem> items) {
        List<Long> orderIds = items.stream()
                .map(item -> item.orderId)
                .distinct()
                .toList();
        return orders.findAllById(orderIds).stream()
                .collect(Collectors.toMap(order -> order.id, order -> order));
    }

    private BigDecimal sumSales(
            List<OrderItem> items,
            Map<Long, ShopOrder> sellerOrders) {
        return items.stream()
                .filter(item -> isSale(item, sellerOrders))
                .map(item -> item.lineTotal == null
                        ? BigDecimal.ZERO : item.lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private BigDecimal sumCommission(
            List<OrderItem> items,
            Map<Long, ShopOrder> sellerOrders) {
        return items.stream()
                .filter(item -> isSale(item, sellerOrders))
                .map(item -> item.commissionAmount == null
                        ? BigDecimal.ZERO : item.commissionAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private boolean isSale(
            OrderItem item,
            Map<Long, ShopOrder> sellerOrders) {
        ShopOrder order = sellerOrders.get(item.orderId);
        return order != null && !"CANCELLED".equals(order.status);
    }

    private BigDecimal sumSalesSince(
            List<OrderItem> items,
            Map<Long, ShopOrder> sellerOrders,
            LocalDateTime start) {
        return items.stream()
                .filter(item -> {
                    ShopOrder order = sellerOrders.get(item.orderId);
                    return isSale(item, sellerOrders)
                            && order.createdAt != null
                            && !order.createdAt.isBefore(start);
                })
                .map(item -> item.lineTotal == null
                        ? BigDecimal.ZERO : item.lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
