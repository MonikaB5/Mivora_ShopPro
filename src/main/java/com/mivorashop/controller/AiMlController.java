package com.mivorashop.controller;

import com.mivorashop.ApiSupport;
import com.mivorashop.AppUser;
import com.mivorashop.UserRepository;
import com.mivorashop.service.MlAnalyticsService;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class AiMlController {

    private final MlAnalyticsService ml;
    private final UserRepository users;

    public AiMlController(MlAnalyticsService ml, UserRepository users) {
        this.ml = ml;
        this.users = users;
    }

    // ---- PUBLIC / CUSTOMER AI & ML ENDPOINTS ----

    @GetMapping("/ai/recommendations")
    public List<Map<String, Object>> recommendations(
            @RequestParam(required = false) Long productId,
            @RequestParam(defaultValue = "8") int limit,
            HttpSession session) {
        AppUser user = ApiSupport.optionalCurrent(session, users);
        return ml.recommend(productId, user == null ? null : user.id, limit);
    }

    @GetMapping("/ai/smart-search")
    public Map<String, Object> smartSearch(@RequestParam(defaultValue = "") String q) {
        return ml.smartSearch(q);
    }

    @GetMapping("/ai/sentiment/product/{productId}")
    public Map<String, Object> productSentiment(@PathVariable Long productId) {
        return ml.analyzeProductSentiment(productId);
    }

    @PostMapping("/ai/assistant")
    public Map<String, Object> assistant(@RequestBody Map<String, String> body, HttpSession session) {
        AppUser user = ApiSupport.optionalCurrent(session, users);
        return ml.shoppingAssistant(body.getOrDefault("message", ""), user);
    }

    // ---- SELLER ML ENDPOINTS (Approved Seller, Strictly Own Data) ----

    @GetMapping("/seller/ai/demand-forecast")
    public List<Map<String, Object>> sellerDemandForecast(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        return ml.demandForecastForSeller(seller.id);
    }

    @GetMapping("/seller/ai/price-advisor")
    public List<Map<String, Object>> sellerPriceAdvisor(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        return ml.priceAdvisorForSeller(seller.id);
    }

    @GetMapping("/seller/ai/sentiment")
    public Map<String, Object> sellerSentiment(HttpSession session) {
        AppUser seller = ApiSupport.requireApprovedSeller(session, users);
        return ml.analyzeSellerSentiment(seller.id);
    }

    // ---- ADMIN ML ENDPOINTS (Admin Only) ----

    @GetMapping("/admin/ai/fraud-risk")
    public List<Map<String, Object>> adminFraudRisk(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return ml.fraudRiskAnalysis();
    }

    @GetMapping("/admin/ai/customer-segments")
    public Map<String, Object> adminCustomerSegments(HttpSession session) {
        ApiSupport.requireRole(session, users, "ADMIN");
        return ml.rfmCustomerSegments();
    }
}
