package com.mivorashop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.mivorashop.entity.Review;
import com.mivorashop.repository.ReviewRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "app.sample-data.enabled=true")
@Transactional
class AiMlFeaturesTest {

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private ProductRepository products;
    @Autowired private ReviewRepository reviews;
    @Autowired private OrderRepository orders;
    @Autowired private PasswordEncoder encoder;

    @Test
    void tfidfRecommendationsAndSmartNaturalLanguageSearchWork() throws Exception {
        Product saree = products.findBySku("MV-SAMPLE-003").orElseThrow();

        // Hybrid TF-IDF recommendations exclude anchor and return ranked matches with reasons
        mvc.perform(get("/api/ai/recommendations").param("productId", String.valueOf(saree.id)).param("limit", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].similarityScore").isNumber())
                .andExpect(jsonPath("$[0].matchReasons[0]").isString())
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain("\"id\":" + saree.id + ","));

        // Smart NL search parses color, category, and maxPrice
        mvc.perform(get("/api/ai/smart-search").param("q", "emerald silk saree under 6000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parsedIntent.color").value("emerald"))
                .andExpect(jsonPath("$.parsedIntent.maxPrice").value(6000))
                .andExpect(jsonPath("$.parsedIntent.category").value("Sarees"))
                .andExpect(jsonPath("$.totalMatches").isNumber());
    }

    @Test
    void reviewSentimentHandlesPositiveNegativeAndNegationFlipping() throws Exception {
        Product pen = products.findBySku("MV-SAMPLE-001").orElseThrow();
        AppUser c1 = saveUser("s1@example.test", "CUSTOMER", "ACTIVE");
        AppUser c2 = saveUser("s2@example.test", "CUSTOMER", "ACTIVE");

        Review r1 = new Review();
        r1.productId = pen.id; r1.sellerId = pen.sellerId; r1.customerId = c1.id;
        r1.customerName = "Happy Buyer"; r1.rating = 5;
        r1.title = "Excellent quality"; r1.comment = "Very smooth writing and premium finish, love it!";
        reviews.save(r1);

        Review r2 = new Review();
        r2.productId = pen.id; r2.sellerId = pen.sellerId; r2.customerId = c2.id;
        r2.customerName = "Unhappy Buyer"; r2.rating = 1;
        r2.title = "Damaged"; r2.comment = "Not good at all, very cheap and broken cap.";
        reviews.save(r2);

        mvc.perform(get("/api/ai/sentiment/product/" + pen.id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalReviews").value(2))
                .andExpect(jsonPath("$.positiveCount").value(1))
                .andExpect(jsonPath("$.negativeCount").value(1))
                .andExpect(jsonPath("$.topPros").isArray())
                .andExpect(jsonPath("$.topCons").isArray());
    }

    @Test
    void sellerForecastPriceAdvisorAndAdminFraudRfmEnforceRbac() throws Exception {
        AppUser seller = users.findByEmail("sk.enterprises@mivorashop.demo").orElseThrow();
        AppUser customer = saveUser("ml-cust@example.test", "CUSTOMER", "ACTIVE");
        AppUser admin = saveUser("ml-admin@example.test", "ADMIN", "ACTIVE");

        // Create normal + anomalous failed order to trigger Z-score / failed payment risk signals
        ShopOrder o1 = new ShopOrder(); o1.customerId = customer.id; o1.customerName = "C";
        o1.totalAmount = new BigDecimal("500.00"); o1.status = "PLACED"; o1.paymentStatus = "VERIFIED_PAID";
        o1.orderNumber = "MV-ML-1"; orders.save(o1);

        ShopOrder o2 = new ShopOrder(); o2.customerId = customer.id; o2.customerName = "C";
        o2.totalAmount = new BigDecimal("50000.00"); o2.status = "PAYMENT_PENDING"; o2.paymentStatus = "FAILED";
        o2.orderNumber = "MV-ML-2"; orders.save(o2);

        // RBAC enforcement
        mvc.perform(get("/api/seller/ai/demand-forecast").session(session(customer))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/ai/fraud-risk").session(session(seller))).andExpect(status().isForbidden());

        // Seller demand forecast & price advisor
        mvc.perform(get("/api/seller/ai/demand-forecast").session(session(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].forecastNext7Days").isNumber())
                .andExpect(jsonPath("$[0].recommendedRestockQty").isNumber())
                .andExpect(jsonPath("$[0].confidence").isString());

        mvc.perform(get("/api/seller/ai/price-advisor").session(session(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").isString())
                .andExpect(jsonPath("$[0].suggestedPrice").isNumber());

        // Admin fraud scoring ranks failed high-value order highest
        mvc.perform(get("/api/admin/ai/fraud-risk").session(session(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderNumber").value("MV-ML-2"))
                .andExpect(jsonPath("$[0].riskScore").value(org.hamcrest.Matchers.greaterThan(25)));

        // Admin RFM customer segmentation
        mvc.perform(get("/api/admin/ai/customer-segments").session(session(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.distribution").isMap())
                .andExpect(jsonPath("$.customers").isArray());
    }

    @Test
    void smartAssistantAnswersOrderAndPaymentAndSearchIntents() throws Exception {
        AppUser customer = saveUser("assist@example.test", "CUSTOMER", "ACTIVE");

        mvc.perform(post("/api/ai/assistant").contentType("application/json")
                .content("{\"message\":\"UPI QR payment security\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("PAYMENT_INFO"));

        mvc.perform(post("/api/ai/assistant").contentType("application/json")
                .content("{\"message\":\"show me leather bag under 5000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("SMART_SEARCH"))
                .andExpect(jsonPath("$.products").isArray());

        mvc.perform(post("/api/ai/assistant").session(session(customer)).contentType("application/json")
                .content("{\"message\":\"where is my order\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("ORDER_EMPTY"));
    }

    private AppUser saveUser(String email, String role, String status) {
        AppUser u = new AppUser("ML Test " + role, email, "9999911111", encoder.encode("StrongPass123!"), role);
        u.status = status;
        return users.save(u);
    }

    private MockHttpSession session(AppUser u) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute("userId", u.id);
        return s;
    }
}
