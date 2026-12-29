package com.mivorashop.service;

import com.mivorashop.Product;
import com.mivorashop.entity.InventoryHistory;
import com.mivorashop.entity.ProductAlert;
import com.mivorashop.entity.ProductPriceHistory;
import com.mivorashop.repository.InventoryHistoryRepository;
import com.mivorashop.repository.ProductAlertRepository;
import com.mivorashop.repository.ProductPriceHistoryRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class InventoryService {

    private final InventoryHistoryRepository inventoryHistory;
    private final ProductPriceHistoryRepository priceHistory;
    private final ProductAlertRepository alerts;
    private final NotificationService notifications;

    public InventoryService(
            InventoryHistoryRepository inventoryHistory,
            ProductPriceHistoryRepository priceHistory,
            ProductAlertRepository alerts,
            NotificationService notifications) {
        this.inventoryHistory = inventoryHistory;
        this.priceHistory = priceHistory;
        this.alerts = alerts;
        this.notifications = notifications;
    }

    public void recordMovement(
            Product product,
            Long variantId,
            String changeType,
            int delta,
            int stockBefore,
            int stockAfter,
            String orderNumber,
            String note,
            Long actorId) {
        InventoryHistory entry = new InventoryHistory();
        entry.productId = product.id;
        entry.variantId = variantId;
        entry.sellerId = product.sellerId == null ? 0L : product.sellerId;
        entry.changeType = changeType;
        entry.quantityDelta = delta;
        entry.stockBefore = stockBefore;
        entry.stockAfter = stockAfter;
        entry.referenceOrderNumber = orderNumber;
        entry.note = note;
        entry.actorId = actorId;
        inventoryHistory.save(entry);

        int threshold = product.lowStockThreshold == null ? 5 : product.lowStockThreshold;
        if (stockAfter == 0 && stockBefore > 0 && product.sellerId != null) {
            notifications.notifyUser(
                    product.sellerId,
                    "OUT_OF_STOCK",
                    "Product out of stock: " + product.name,
                    "Stock reached 0. Refill soon to avoid lost sales.",
                    "/seller.html#inventory");
        } else if (stockAfter > 0 && stockAfter <= threshold && stockBefore > threshold && product.sellerId != null) {
            notifications.notifyUser(
                    product.sellerId,
                    "LOW_STOCK",
                    "Low stock alert: " + product.name,
                    "Only " + stockAfter + " unit(s) remaining (threshold: " + threshold + ").",
                    "/seller.html#inventory");
        }

        // Back-in-stock customer alerts
        if (stockBefore <= 0 && stockAfter > 0) {
            List<ProductAlert> pending = alerts.findByProductIdAndAlertTypeAndTriggeredFalse(
                    product.id, "BACK_IN_STOCK");
            for (ProductAlert alert : pending) {
                alert.triggered = true;
                alert.triggeredAt = LocalDateTime.now();
                alerts.save(alert);
                notifications.notifyUser(
                        alert.customerId,
                        "BACK_IN_STOCK",
                        "Back in stock: " + product.name,
                        product.name + " is available again (" + stockAfter + " in stock).",
                        "/product.html?id=" + product.id);
            }
        }
    }

    public void recordPriceChange(Product product, BigDecimal oldPrice, BigDecimal newPrice, Long actorId) {
        if (newPrice == null) return;
        if (oldPrice != null && oldPrice.compareTo(newPrice) == 0) return;
        priceHistory.save(new ProductPriceHistory(
                product.id, oldPrice, newPrice, product.discountPercentage, actorId));

        if (oldPrice != null && newPrice.compareTo(oldPrice) < 0) {
            List<ProductAlert> pending = alerts.findByProductIdAndAlertTypeAndTriggeredFalse(
                    product.id, "PRICE_DROP");
            for (ProductAlert alert : pending) {
                if (alert.targetPrice == null || newPrice.compareTo(alert.targetPrice) <= 0) {
                    alert.triggered = true;
                    alert.triggeredAt = LocalDateTime.now();
                    alerts.save(alert);
                    notifications.notifyUser(
                            alert.customerId,
                            "PRICE_DROP",
                            "Price drop on " + product.name,
                            "Price dropped from ₹" + oldPrice + " to ₹" + newPrice + "!",
                            "/product.html?id=" + product.id);
                }
            }
        }
    }
}
