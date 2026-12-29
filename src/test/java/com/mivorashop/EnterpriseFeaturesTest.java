package com.mivorashop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mivorashop.entity.Coupon;
import com.mivorashop.repository.*;
import com.mivorashop.service.SecurityTokenService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EnterpriseFeaturesTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository users;
    @Autowired private ProductRepository products;
    @Autowired private CouponRepository coupons;
    @Autowired private SellerSubOrderRepository subOrders;
    @Autowired private PaymentRepository payments;
    @Autowired private AuditLogRepository auditLogs;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private SecurityTokenService tokenService;

    private AppUser customer;
    private AppUser seller1;
    private AppUser seller2;
    private AppUser admin;
    private Product prod1;
    private Product prod2;

    @BeforeEach
    void setUp() {
        customer = createUser("ent-cust@example.test", "CUSTOMER", "ACTIVE", null);
        seller1 = createUser("ent-seller1@example.test", "SELLER", "APPROVED", "Emerald Silks");
        seller2 = createUser("ent-seller2@example.test", "SELLER", "APPROVED", "Gold Footwear");
        admin = createUser("ent-admin@example.test", "ADMIN", "ACTIVE", null);

        prod1 = new Product();
        prod1.name = "Kanjeevaram Silk Saree";
        prod1.brand = "Emerald Heritage";
        prod1.price = new BigDecimal("2000.00");
        prod1.originalPrice = new BigDecimal("2500.00");
        prod1.discountPercentage = new BigDecimal("20.00");
        prod1.stock = 10;
        prod1.sellerId = seller1.id;
        prod1.color = "Emerald Green, Gold";
        prod1.size = "Free Size";
        prod1.fabric = "Pure Kanjeevaram Silk";
        prod1.featured = true;
        prod1.trending = true;
        prod1.status = "ACTIVE";
        prod1 = products.save(prod1);

        prod2 = new Product();
        prod2.name = "Leather Formal Shoes";
        prod2.brand = "Mivora Luxe";
        prod2.price = new BigDecimal("1000.00");
        prod2.stock = 5;
        prod2.sellerId = seller2.id;
        prod2.color = "Brown, Black";
        prod2.size = "8, 9, 10";
        prod2.material = "Genuine Leather";
        prod2.status = "ACTIVE";
        prod2 = products.save(prod2);
    }

    @Test
    void multiVendorCheckoutSplitsSubOrdersAndHandlesCouponAndStock() throws Exception {
        Coupon c = new Coupon();
        c.code = "SAVE10";
        c.discountType = "PERCENT";
        c.discountValue = new BigDecimal("10");
        c.minOrderAmount = new BigDecimal("500");
        c.active = true;
        coupons.save(c);

        MockHttpSession custSession = sessionFor(customer);

        // Add products from TWO different sellers
        mvc.perform(post("/api/cart/items").session(custSession)
                .contentType("application/json")
                .content("{\"productId\":" + prod1.id + ",\"quantity\":1,\"selectedColor\":\"Emerald Green\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/cart/items").session(custSession)
                .contentType("application/json")
                .content("{\"productId\":" + prod2.id + ",\"quantity\":1,\"selectedSize\":\"9\"}"))
                .andExpect(status().isOk());

        // Checkout with coupon + city (triggers free delivery >= 999)
        MvcResult res = mvc.perform(post("/api/orders/checkout").session(custSession)
                .contentType("application/json")
                .content("""
                    {
                      "paymentMethod":"COD",
                      "shippingName":"Priya Sharma",
                      "shippingPhone":"9999988888",
                      "shippingAddress":"42 MG Road",
                      "shippingCity":"Bengaluru",
                      "shippingState":"Karnataka",
                      "shippingPostalCode":"560001",
                      "couponCode":"SAVE10"
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotalAmount").value(3000.0))
                .andExpect(jsonPath("$.discountAmount").value(300.0))
                .andExpect(jsonPath("$.totalAmount").value(2700.0))
                .andExpect(jsonPath("$.deliveryCharge").value(0.0))
                .andReturn();

        long orderId = objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asLong();

        // Verify order was split into 2 seller sub-orders
        var subs = subOrders.findByOrderIdOrderByIdAsc(orderId);
        assertThat(subs).hasSize(2);
        assertThat(subs.stream().map(s -> s.sellerId)).containsExactlyInAnyOrder(seller1.id, seller2.id);

        // Verify Seller 1 can advance ONLY their own sub-order through PENDING->CONFIRMED->PROCESSING->PACKED->SHIPPED->DELIVERED
        Long s1SubId = subs.stream().filter(s -> seller1.id.equals(s.sellerId)).findFirst().orElseThrow().id;
        Long s2SubId = subs.stream().filter(s -> seller2.id.equals(s.sellerId)).findFirst().orElseThrow().id;

        mvc.perform(put("/api/seller/suborders/" + s2SubId + "/status").session(sessionFor(seller1))
                .contentType("application/json").content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isForbidden());

        for (String st : new String[]{"CONFIRMED", "PROCESSING", "PACKED", "SHIPPED", "DELIVERED"}) {
            mvc.perform(put("/api/seller/suborders/" + s1SubId + "/status").session(sessionFor(seller1))
                    .contentType("application/json").content("{\"status\":\"" + st + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value(st));
        }

        // Verify Business Reach shows real aggregated Bengaluru / Karnataka data
        mvc.perform(get("/api/seller/business-reach").session(sessionFor(seller1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.distinctCities").value(1))
                .andExpect(jsonPath("$.byCity[0].city").value("Bengaluru"));

        // Verify Printable Invoice works for customer
        mvc.perform(get("/api/orders/" + orderId + "/invoice").session(custSession))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Mivora")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("SAVE10")));
    }

    @Test
    void upiQrPaymentRequiresVerificationAndNeverAutoConfirms() throws Exception {
        MockHttpSession custSession = sessionFor(customer);
        MvcResult ordRes = mvc.perform(post("/api/orders/checkout").session(custSession)
                .contentType("application/json")
                .content("""
                    {
                      "paymentMethod":"UPI_QR",
                      "productId":%d,
                      "quantity":1,
                      "shippingName":"Buyer",
                      "shippingPhone":"8888877777",
                      "shippingAddress":"12 Park St",
                      "shippingCity":"Chennai",
                      "shippingState":"Tamil Nadu"
                    }
                    """.formatted(prod1.id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("AWAITING_VERIFICATION"))
                .andExpect(jsonPath("$.status").value("PAYMENT_PENDING"))
                .andReturn();

        long orderId = objectMapper.readTree(ordRes.getResponse().getContentAsString()).get("id").asLong();

        // Customer submits UTR reference -> MUST remain AWAITING_VERIFICATION
        mvc.perform(post("/api/payments/upi-qr/" + orderId + "/submit-reference").session(custSession)
                .contentType("application/json")
                .content("{\"utrReference\":\"432198765432\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AWAITING_VERIFICATION"));

        // Customer cannot call admin verify endpoint
        long paymentId = payments.findFirstByOrderIdOrderByCreatedAtDesc(orderId).orElseThrow().id;
        mvc.perform(post("/api/payments/admin/" + paymentId + "/verify").session(custSession)
                .contentType("application/json")
                .content("{\"approved\":true}"))
                .andExpect(status().isForbidden());

        // Admin verifies payment -> now order & payment confirm
        mvc.perform(post("/api/payments/admin/" + paymentId + "/verify").session(sessionFor(admin))
                .contentType("application/json")
                .content("{\"approved\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED_PAID"));
    }

    @Test
    void sandboxPaymentRejectsTamperedSignatureAndAcceptsValidSignature() throws Exception {
        MockHttpSession custSession = sessionFor(customer);
        MvcResult ordRes = mvc.perform(post("/api/orders/checkout").session(custSession)
                .contentType("application/json")
                .content("""
                    {
                      "paymentMethod":"SANDBOX_GATEWAY",
                      "productId":%d,
                      "quantity":1,
                      "shippingName":"Buyer",
                      "shippingPhone":"7777766666",
                      "shippingAddress":"5 Anna Salai"
                    }
                    """.formatted(prod2.id)))
                .andExpect(status().isOk())
                .andReturn();
        long orderId = objectMapper.readTree(ordRes.getResponse().getContentAsString()).get("id").asLong();

        MvcResult chRes = mvc.perform(post("/api/payments/sandbox/" + orderId + "/create-challenge").session(custSession))
                .andExpect(status().isOk()).andReturn();
        JsonNode ch = objectMapper.readTree(chRes.getResponse().getContentAsString());

        // Tampered signature MUST be rejected
        mvc.perform(post("/api/payments/sandbox/" + orderId + "/verify").session(custSession)
                .contentType("application/json")
                .content("{\"outcome\":\"SUCCESS\",\"gatewayPaymentId\":\"" + ch.get("gatewayPaymentId").asText() + "\",\"signature\":\"FORGED\"}"))
                .andExpect(status().isBadRequest());

        // Valid signature MUST confirm order
        mvc.perform(post("/api/payments/sandbox/" + orderId + "/verify").session(custSession)
                .contentType("application/json")
                .content("{\"outcome\":\"SUCCESS\",\"gatewayPaymentId\":\"" + ch.get("gatewayPaymentId").asText() + "\",\"signature\":\"" + ch.get("signature").asText() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("SANDBOX_VERIFIED_PAID"));
    }

    @Test
    void wishlistAddressesReviewsAndSupportTicketWorkflow() throws Exception {
        MockHttpSession custSession = sessionFor(customer);

        // Wishlist add -> list -> move to cart
        mvc.perform(post("/api/wishlist/" + prod1.id).session(custSession)).andExpect(status().isOk());
        mvc.perform(get("/api/wishlist").session(custSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].available").value(true));
        mvc.perform(post("/api/wishlist/" + prod1.id + "/move-to-cart").session(custSession)).andExpect(status().isOk());

        // Saved address add & list
        mvc.perform(post("/api/customer/addresses").session(custSession)
                .contentType("application/json")
                .content("""
                    {"label":"Home","recipientName":"Priya","phone":"9999900000",
                     "streetAddress":"10 Rose Lane","city":"Mumbai","state":"Maharashtra","postalCode":"400001"}
                    """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true));

        // Product review (before purchase -> verifiedPurchase=false)
        mvc.perform(post("/api/products/" + prod1.id + "/reviews").session(custSession)
                .contentType("application/json")
                .content("{\"rating\":5,\"sellerRating\":5,\"title\":\"Lovely silk\",\"comment\":\"Rich emerald finish!\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verifiedPurchase").value(false));

        // Product catalog search + facets + compare
        mvc.perform(get("/api/catalog/search").param("brand", "Emerald Heritage").param("inStock", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/catalog/compare").param("ids", prod1.id + "," + prod2.id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // Support ticket + admin resolution
        MvcResult tktRes = mvc.perform(post("/api/support/tickets").session(custSession)
                .contentType("application/json")
                .content("{\"category\":\"ORDER\",\"subject\":\"Delivery ETA\",\"message\":\"When will my saree arrive?\"}"))
                .andExpect(status().isCreated()).andReturn();
        long tktId = objectMapper.readTree(tktRes.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(put("/api/admin/tickets/" + tktId).session(sessionFor(admin))
                .contentType("application/json")
                .content("{\"status\":\"RESOLVED\",\"adminResponse\":\"Dispatches tomorrow.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        // Audit logs populated
        assertThat(auditLogs.findTop200ByOrderByCreatedAtDesc()).isNotEmpty();

        // Admin overview & CSV export & Seller CSV export
        mvc.perform(get("/api/admin/overview").session(sessionFor(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSellers").isNumber());
        mvc.perform(get("/api/admin/reports/export").param("type", "orders").session(sessionFor(admin)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));
        mvc.perform(get("/api/seller/reports/export").session(sessionFor(seller1)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));

        // JWT token verification works cleanly
        String jwt = tokenService.issueJwt(customer.id, "CUSTOMER");
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(customer.email));
    }

    @Test
    void insufficientStockAndOrderCancellationRestoreInventory() throws Exception {
        MockHttpSession custSession = sessionFor(customer);
        // Overselling attempt must fail with 400
        mvc.perform(post("/api/orders/checkout").session(custSession)
                .contentType("application/json")
                .content("""
                    {"paymentMethod":"COD","productId":%d,"quantity":50,
                     "shippingName":"Buyer","shippingPhone":"9990001111","shippingAddress":"1 Road"}
                    """.formatted(prod2.id)))
                .andExpect(status().isBadRequest());
        assertThat(products.findById(prod2.id).orElseThrow().stock).isEqualTo(5);

        // Valid purchase decrements stock, cancel restores it
        MvcResult ordRes = mvc.perform(post("/api/orders/checkout").session(custSession)
                .contentType("application/json")
                .content("""
                    {"paymentMethod":"COD","productId":%d,"quantity":2,
                     "shippingName":"Buyer","shippingPhone":"9990001111","shippingAddress":"1 Road"}
                    """.formatted(prod2.id)))
                .andExpect(status().isOk()).andReturn();
        long orderId = objectMapper.readTree(ordRes.getResponse().getContentAsString()).get("id").asLong();
        assertThat(products.findById(prod2.id).orElseThrow().stock).isEqualTo(3);

        mvc.perform(post("/api/orders/" + orderId + "/cancel").session(custSession)
                .contentType("application/json").content("{\"reason\":\"Ordered by mistake\"}"))
                .andExpect(status().isOk());
        assertThat(products.findById(prod2.id).orElseThrow().stock).isEqualTo(5);
    }

    private AppUser createUser(String email, String role, String status, String shopName) {
        AppUser u = new AppUser("Ent Test " + role, email, "9999999999", passwordEncoder.encode("StrongPass123!"), role);
        u.status = status;
        u.shopName = shopName;
        return users.save(u);
    }

    private MockHttpSession sessionFor(AppUser u) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute("userId", u.id);
        return s;
    }
}
