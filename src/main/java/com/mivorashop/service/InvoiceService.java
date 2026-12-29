package com.mivorashop.service;

import com.mivorashop.OrderItem;
import com.mivorashop.ShopOrder;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Generates printable luxury-themed HTML invoices for verified customer orders.
 */
@Service
public class InvoiceService {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    public String renderHtmlInvoice(ShopOrder order, List<OrderItem> items) {
        StringBuilder rows = new StringBuilder();
        for (OrderItem item : items) {
            String variant = "";
            if (item.selectedColor != null || item.selectedSize != null) {
                variant = " <span style=\"color:#64748b;font-size:12px;\">("
                        + esc(item.selectedColor == null ? "" : item.selectedColor)
                        + (item.selectedColor != null && item.selectedSize != null ? " · " : "")
                        + esc(item.selectedSize == null ? "" : item.selectedSize) + ")</span>";
            }
            rows.append("<tr>")
                    .append("<td>").append(esc(item.productName)).append(variant).append("</td>")
                    .append("<td style=\"text-align:center\">").append(item.quantity).append("</td>")
                    .append("<td style=\"text-align:right\">₹").append(fmtMoney(item.unitPrice)).append("</td>")
                    .append("<td style=\"text-align:right\">₹").append(fmtMoney(item.lineTotal)).append("</td>")
                    .append("</tr>");
        }

        BigDecimal subtotal = order.subtotalAmount != null ? order.subtotalAmount : order.totalAmount;
        BigDecimal discount = order.discountAmount != null ? order.discountAmount : BigDecimal.ZERO;
        BigDecimal delivery = order.deliveryCharge != null ? order.deliveryCharge : BigDecimal.ZERO;
        String date = order.createdAt == null ? "" : order.createdAt.format(FMT);

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <title>Invoice %s | MivoraShop</title>
                  <style>
                    body { font-family: Inter, Arial, sans-serif; background: #F5F0E6; color: #1E2924; margin: 0; padding: 32px; }
                    .invoice { max-width: 780px; margin: 0 auto; background: #FFFFFF; border-radius: 12px; padding: 40px; border: 1px solid #e6dfd1; box-shadow: 0 12px 32px rgba(6,78,59,0.08); }
                    .head { display: flex; justify-content: space-between; align-items: start; border-bottom: 2px solid #C6A15B; padding-bottom: 20px; }
                    .brand { color: #064E3B; font-size: 26px; font-weight: 800; }
                    .brand span { color: #C6A15B; }
                    .meta { text-align: right; font-size: 13px; color: #52615a; }
                    .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 24px; margin: 24px 0; font-size: 13px; line-height: 1.6; }
                    h4 { margin: 0 0 6px; color: #064E3B; text-transform: uppercase; letter-spacing: 1px; font-size: 11px; }
                    table { width: 100%%; border-collapse: collapse; margin-top: 12px; font-size: 14px; }
                    th { background: #064E3B; color: #FFFFFF; padding: 10px 12px; text-align: left; }
                    td { padding: 12px; border-bottom: 1px solid #ece7dc; }
                    .totals { margin-top: 20px; margin-left: auto; max-width: 300px; font-size: 14px; }
                    .totals div { display: flex; justify-content: space-between; padding: 6px 0; }
                    .grand { border-top: 2px solid #064E3B; font-weight: 800; font-size: 17px; color: #064E3B; padding-top: 10px; }
                    .print-btn { background: #064E3B; color: #fff; border: 0; padding: 10px 18px; border-radius: 6px; cursor: pointer; margin-top: 24px; }
                    @media print { .print-btn { display: none; } body { background: #fff; padding: 0; } .invoice { box-shadow: none; border: none; } }
                  </style>
                </head>
                <body>
                  <div class="invoice">
                    <div class="head">
                      <div>
                        <div class="brand">Mivora<span>Shop</span></div>
                        <small style="letter-spacing:2px;color:#718078;">TAX INVOICE & ORDER RECEIPT</small>
                      </div>
                      <div class="meta">
                        <div><strong>Invoice / Order:</strong> %s</div>
                        <div><strong>Date:</strong> %s</div>
                        <div><strong>Status:</strong> %s</div>
                      </div>
                    </div>
                    <div class="grid">
                      <div>
                        <h4>Billed & Shipped To</h4>
                        <div><strong>%s</strong></div>
                        <div>%s</div>
                        <div>%s</div>
                        <div>Phone: %s</div>
                      </div>
                      <div>
                        <h4>Payment Summary</h4>
                        <div><strong>Method:</strong> %s</div>
                        <div><strong>Status:</strong> %s</div>
                        <div><strong>Reference:</strong> %s</div>
                      </div>
                    </div>
                    <table>
                      <thead>
                        <tr><th>Item</th><th style="text-align:center">Qty</th><th style="text-align:right">Unit Price</th><th style="text-align:right">Line Total</th></tr>
                      </thead>
                      <tbody>%s</tbody>
                    </table>
                    <div class="totals">
                      <div><span>Subtotal</span><span>₹%s</span></div>
                      <div><span>Discount %s</span><span>-₹%s</span></div>
                      <div><span>Delivery</span><span>%s</span></div>
                      <div class="grand"><span>Total</span><span>₹%s</span></div>
                    </div>
                    <button class="print-btn" onclick="window.print()">Print / Save PDF</button>
                  </div>
                </body>
                </html>
                """.formatted(
                esc(order.orderNumber),
                esc(order.orderNumber),
                esc(date),
                esc(order.status),
                esc(order.shippingName != null ? order.shippingName : order.customerName),
                esc(order.shippingAddress),
                esc((order.shippingCity != null ? order.shippingCity + ", " : "") + (order.shippingState != null ? order.shippingState : "")),
                esc(order.shippingPhone),
                esc(order.paymentMethod),
                esc(order.paymentStatus),
                esc(order.paymentReference != null ? order.paymentReference : "N/A"),
                rows,
                fmtMoney(subtotal),
                order.couponCode != null ? "(" + esc(order.couponCode) + ")" : "",
                fmtMoney(discount),
                delivery.compareTo(BigDecimal.ZERO) == 0 ? "FREE" : "₹" + fmtMoney(delivery),
                fmtMoney(order.totalAmount));
    }

    private String fmtMoney(BigDecimal val) {
        return val == null ? "0.00" : String.format("%.2f", val);
    }

    private String esc(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
