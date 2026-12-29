package com.mivorashop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mivorashop.controller.PaymentController;
import com.mivorashop.repository.SellerProfileRepository;
import com.mivorashop.service.SampleDataBootstrap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.sample-data.enabled=true",
        "app.payment.sandbox-enabled=true"
})
@Transactional
class SampleDataAndQrWebhookTest {

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository users;
    @Autowired private SellerProfileRepository sellerProfiles;
    @Autowired private ProductRepository products;
    @Autowired private SampleDataBootstrap sampleDataBootstrap;
    @Autowired private PaymentController paymentController;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void thirtySampleSellersAndThirtySixProductsSeedIdempotentlyWithPermanentImages() {
        List<AppUser> sampleSellers = users.findByRole("SELLER").stream()
                .filter(u -> u.email.endsWith("@mivorashop.demo"))
                .toList();
        assertThat(sampleSellers).hasSize(30);
        assertThat(sampleSellers).allMatch(u -> "APPROVED".equals(u.status));
        assertThat(sampleSellers).allMatch(u -> sellerProfiles.findByUserId(u.id).isPresent());

        List<Product> sampleProducts = products.findAll().stream()
                .filter(p -> p.sku != null && p.sku.startsWith("MV-SAMPLE-"))
                .toList();
        assertThat(sampleProducts).hasSize(36);

        // All 30 distinct sample sellers have at least 1 product
        Set<Long> sellerIds = sampleProducts.stream().map(p -> p.sellerId).collect(Collectors.toSet());
        assertThat(sellerIds).hasSize(30);

        // Every image path points to an existing classpath resource in /static/images/products
        for (Product p : sampleProducts) {
            assertThat(p.imageUrl).startsWith("/images/products/");
            assertThat(p.imageUrl.endsWith(".jpg") || p.imageUrl.endsWith(".svg")).isTrue();
            assertThat(getClass().getResource("/static" + p.imageUrl))
                    .as("Missing classpath image resource: /static" + p.imageUrl)
                    .isNotNull();
        }

        // Re-running seeder MUST NOT create duplicates
        sampleDataBootstrap.run();
        assertThat(users.findByRole("SELLER").stream().filter(u -> u.email.endsWith("@mivorashop.demo")).count()).isEqualTo(30);
        assertThat(products.findAll().stream().filter(p -> p.sku != null && p.sku.startsWith("MV-SAMPLE-")).count()).isEqualTo(36);
    }

    @Test
    void dynamicQrSvgAndAuthenticatedWebhookEnforceAllSecurityChecks() throws Exception {
        AppUser customer = new AppUser("QR Buyer", "qr-buyer@example.test", "9999911111",
                passwordEncoder.encode("StrongPass123!"), "CUSTOMER");
        customer.status = "ACTIVE";
        customer = users.save(customer);

        AppUser seller = users.findByEmail("sk.enterprises@mivorashop.demo").orElseThrow();
        Product pen = products.findBySku("MV-SAMPLE-001").orElseThrow();
        int initialStock = pen.stock;

        MockHttpSession custSession = new MockHttpSession();
        custSession.setAttribute("userId", customer.id);

        // Customer & Seller MUST be blocked from admin QR settings
        mvc.perform(put("/api/admin/settings").session(custSession)
                .contentType("application/json").content("{\"qrImageUrl\":\"https://evil.example/qr.png\"}"))
                .andExpect(status().isForbidden());
        MockHttpSession sellerSession = new MockHttpSession();
        sellerSession.setAttribute("userId", seller.id);
        mvc.perform(put("/api/admin/settings").session(sellerSession)
                .contentType("application/json").content("{\"qrImageUrl\":\"https://evil.example/qr.png\"}"))
                .andExpect(status().isForbidden());

        // Checkout with DYNAMIC_UPI_QR -> starts PENDING / PAYMENT_PENDING
        MvcResult ordRes = mvc.perform(post("/api/orders/checkout").session(custSession)
                .contentType("application/json")
                .content("""
                    {"paymentMethod":"DYNAMIC_UPI_QR","productId":%d,"quantity":1,
                     "shippingName":"QR Buyer","shippingPhone":"9999911111","shippingAddress":"1 MG Road"}
                    """.formatted(pen.id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.status").value("PAYMENT_PENDING"))
                .andReturn();
        long orderId = objectMapper.readTree(ordRes.getResponse().getContentAsString()).get("id").asLong();
        String orderNum = objectMapper.readTree(ordRes.getResponse().getContentAsString()).get("orderNumber").asText();

        // Real scannable Dynamic UPI QR SVG renders cleanly
        mvc.perform(get("/api/payments/dynamic-qr/" + orderId + "/qr.svg").session(custSession))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("image/svg+xml"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("<svg")));

        // 1. Invalid webhook signature MUST be rejected (401)
        String badPayload = "{\"eventId\":\"EVT-1\",\"orderNumber\":\"" + orderNum + "\",\"amount\":\"899.00\",\"currency\":\"INR\",\"status\":\"SUCCESS\"}";
        mvc.perform(post("/api/payments/webhook/MIVORA_DYNAMIC_UPI_SANDBOX")
                .header("X-Webhook-Signature", "forged-sig")
                .contentType("application/json").content(badPayload))
                .andExpect(status().isUnauthorized());

        // 2. Wrong amount with valid signature MUST be rejected (400)
        String wrongAmt = "{\"eventId\":\"EVT-2\",\"orderNumber\":\"" + orderNum + "\",\"amount\":\"1.00\",\"currency\":\"INR\",\"status\":\"SUCCESS\"}";
        mvc.perform(post("/api/payments/webhook/MIVORA_DYNAMIC_UPI_SANDBOX")
                .header("X-Webhook-Signature", paymentController.computeWebhookSignatureForTest(wrongAmt))
                .contentType("application/json").content(wrongAmt))
                .andExpect(status().isBadRequest());

        // 3. Wrong currency with valid signature MUST be rejected (400)
        String wrongCur = "{\"eventId\":\"EVT-3\",\"orderNumber\":\"" + orderNum + "\",\"amount\":\"899.00\",\"currency\":\"USD\",\"status\":\"SUCCESS\"}";
        mvc.perform(post("/api/payments/webhook/MIVORA_DYNAMIC_UPI_SANDBOX")
                .header("X-Webhook-Signature", paymentController.computeWebhookSignatureForTest(wrongCur))
                .contentType("application/json").content(wrongCur))
                .andExpect(status().isBadRequest());

        // 4. Valid signed SUCCESS webhook confirms order
        String goodPayload = "{\"eventId\":\"EVT-GOOD-1\",\"orderNumber\":\"" + orderNum + "\",\"amount\":\"899.00\",\"currency\":\"INR\",\"status\":\"SUCCESS\",\"gatewayPaymentId\":\"TXN-OK-1\"}";
        String goodSig = paymentController.computeWebhookSignatureForTest(goodPayload);
        mvc.perform(post("/api/payments/webhook/MIVORA_DYNAMIC_UPI_SANDBOX")
                .header("X-Webhook-Signature", goodSig)
                .contentType("application/json").content(goodPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.duplicate").value(false));

        // 5. Duplicate replay of same eventId is ignored idempotently
        mvc.perform(post("/api/payments/webhook/MIVORA_DYNAMIC_UPI_SANDBOX")
                .header("X-Webhook-Signature", goodSig)
                .contentType("application/json").content(goodPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duplicate").value(true))
                .andExpect(jsonPath("$.status").value("DUPLICATE_IGNORED"));

        // 6. Seller sees only their own sample products (SK Enterprises owns MV-SAMPLE-001 and MV-SAMPLE-031)
        mvc.perform(get("/api/seller/products").session(sellerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        // 7. Cancel payment on a second order restores stock
        MvcResult ord2 = mvc.perform(post("/api/orders/checkout").session(custSession)
                .contentType("application/json")
                .content("""
                    {"paymentMethod":"DYNAMIC_UPI_QR","productId":%d,"quantity":2,
                     "shippingName":"QR Buyer","shippingPhone":"9999911111","shippingAddress":"1 MG Road"}
                    """.formatted(pen.id)))
                .andExpect(status().isOk()).andReturn();
        long order2Id = objectMapper.readTree(ord2.getResponse().getContentAsString()).get("id").asLong();
        assertThat(products.findById(pen.id).orElseThrow().stock).isEqualTo(initialStock - 3);

        mvc.perform(post("/api/payments/" + order2Id + "/cancel").session(custSession))
                .andExpect(status().isOk());
        assertThat(products.findById(pen.id).orElseThrow().stock).isEqualTo(initialStock - 1);
    }
}
