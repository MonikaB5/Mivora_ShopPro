package com.mivorashop.service;

import com.mivorashop.*;
import com.mivorashop.entity.*;
import com.mivorashop.repository.*;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Pure-Java deterministic Applied ML & NLP Service backed 100% by live MySQL records.
 * Zero external cloud API dependencies; zero fabricated outputs.
 *
 * Algorithms included:
 * 1. Hybrid TF-IDF Cosine Similarity + Behavioral Recommendation Engine
 * 2. Smart Natural-Language Query & Intent Parser
 * 3. Demand Forecasting (Weighted Moving Average + OLS Linear Trend)
 * 4. Multi-Signal Z-Score Fraud / Anomaly Risk Scoring
 * 5. Dynamic Pricing Advisor (Category Median + Conversion Ratio)
 * 6. Lexicon + Negation/Intensifier Review Sentiment Analysis
 * 7. RFM (Recency, Frequency, Monetary) Customer Segmentation
 * 8. Grounded Live-DB Shopping Assistant
 */
@Service
public class MlAnalyticsService {

    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "for", "with", "from", "that", "this", "are", "was", "were",
            "have", "has", "had", "not", "but", "you", "your", "all", "can", "will",
            "show", "me", "find", "best", "under", "below", "above", "over", "size",
            "want", "need", "looking", "please", "give", "get", "some", "any", "into");

    private static final Set<String> POSITIVE_WORDS = Set.of(
            "excellent", "amazing", "awesome", "great", "good", "love", "loved", "lovely",
            "perfect", "beautiful", "rich", "premium", "soft", "comfortable", "fast",
            "authentic", "durable", "stylish", "worth", "happy", "best", "superb", "nice",
            "elegant", "smooth", "crisp", "quality", "recommend", "recommended", "stunning");

    private static final Set<String> NEGATIVE_WORDS = Set.of(
            "bad", "poor", "worst", "terrible", "broken", "damaged", "late", "slow",
            "cheap", "fake", "torn", "defective", "refund", "return", "wrong", "hate",
            "disappointed", "disappointing", "awful", "horrible", "small", "tight", "faded");

    private static final Set<String> INTENSIFIERS = Set.of("very", "really", "super", "extremely", "highly", "so");
    private static final Set<String> NEGATORS = Set.of("not", "no", "never", "hardly", "barely", "isnt", "wasnt", "dont");

    private static final List<String> KNOWN_COLORS = List.of(
            "emerald", "green", "gold", "champagne", "ivory", "white", "black", "blue",
            "navy", "brown", "cognac", "tan", "burgundy", "maroon", "red", "teal", "charcoal", "sage", "grey");

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final UserRepository users;
    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final PaymentRepository payments;
    private final ReviewRepository reviews;
    private final WishlistItemRepository wishlist;
    private final RecentlyViewedRepository recentlyViewed;
    private final SellerSubOrderRepository subOrders;
    private final PlatformSettingService platformSettings;

    public MlAnalyticsService(
            ProductRepository products,
            CategoryRepository categories,
            UserRepository users,
            OrderRepository orders,
            OrderItemRepository orderItems,
            PaymentRepository payments,
            ReviewRepository reviews,
            WishlistItemRepository wishlist,
            RecentlyViewedRepository recentlyViewed,
            SellerSubOrderRepository subOrders,
            PlatformSettingService platformSettings) {
        this.products = products;
        this.categories = categories;
        this.users = users;
        this.orders = orders;
        this.orderItems = orderItems;
        this.payments = payments;
        this.reviews = reviews;
        this.wishlist = wishlist;
        this.recentlyViewed = recentlyViewed;
        this.subOrders = subOrders;
        this.platformSettings = platformSettings;
    }

    // =====================================================================
    // 1. HYBRID TF-IDF COSINE SIMILARITY RECOMMENDATION ENGINE
    // =====================================================================

    public List<Map<String, Object>> recommend(Long anchorProductId, Long customerId, int limit) {
        List<Product> active = products.findByStatusOrderByCreatedAtDesc("ACTIVE").stream()
                .filter(p -> p.approvalStatus == null || "APPROVED".equalsIgnoreCase(p.approvalStatus))
                .toList();
        if (active.isEmpty()) return List.of();

        Map<Long, Map<String, Double>> tfidf = buildTfIdfVectors(active);
        Map<Long, String> catNames = categories.findAll().stream().collect(Collectors.toMap(c -> c.id, c -> c.name));

        // Build user/anchor target vector
        Map<String, Double> targetVec = new HashMap<>();
        Set<Long> excludeIds = new HashSet<>();
        Set<Long> preferredCategories = new HashSet<>();
        Set<String> preferredBrands = new HashSet<>();

        if (anchorProductId != null) {
            excludeIds.add(anchorProductId);
            active.stream().filter(p -> p.id.equals(anchorProductId)).findFirst().ifPresent(anchor -> {
                mergeVec(targetVec, tfidf.getOrDefault(anchor.id, Map.of()), 1.5);
                if (anchor.categoryId != null) preferredCategories.add(anchor.categoryId);
                if (anchor.brand != null) preferredBrands.add(anchor.brand.toLowerCase(Locale.ROOT));
            });
        }

        if (customerId != null) {
            for (RecentlyViewed rv : recentlyViewed.findByCustomerIdOrderByViewedAtDesc(customerId).stream().limit(5).toList()) {
                mergeVec(targetVec, tfidf.getOrDefault(rv.productId, Map.of()), 0.8);
                active.stream().filter(p -> p.id.equals(rv.productId)).findFirst().ifPresent(p -> {
                    if (p.categoryId != null) preferredCategories.add(p.categoryId);
                });
            }
            for (WishlistItem wi : wishlist.findByCustomerIdOrderByCreatedAtDesc(customerId).stream().limit(5).toList()) {
                mergeVec(targetVec, tfidf.getOrDefault(wi.productId, Map.of()), 1.2);
                active.stream().filter(p -> p.id.equals(wi.productId)).findFirst().ifPresent(p -> {
                    if (p.categoryId != null) preferredCategories.add(p.categoryId);
                    if (p.brand != null) preferredBrands.add(p.brand.toLowerCase(Locale.ROOT));
                });
            }
        }

        long maxSold = active.stream().mapToLong(p -> p.soldCount == null ? 0L : p.soldCount).max().orElse(1L);
        List<Map<String, Object>> scored = new ArrayList<>();
        for (Product p : active) {
            if (excludeIds.contains(p.id)) continue;
            double cosSim = targetVec.isEmpty() ? 0.0 : cosineSimilarity(targetVec, tfidf.getOrDefault(p.id, Map.of()));
            double popScore = (p.soldCount == null ? 0.0 : p.soldCount) / Math.max(1.0, maxSold);
            double ratingScore = (p.ratingAvg == null ? 0.0 : p.ratingAvg.doubleValue()) / 5.0;
            boolean sameCat = p.categoryId != null && preferredCategories.contains(p.categoryId);
            boolean sameBrand = p.brand != null && preferredBrands.contains(p.brand.toLowerCase(Locale.ROOT));

            double finalScore = (cosSim * 0.55)
                    + (sameCat ? 0.18 : 0.0)
                    + (sameBrand ? 0.08 : 0.0)
                    + (ratingScore * 0.12)
                    + (popScore * 0.07);

            List<String> reasons = new ArrayList<>();
            if (cosSim >= 0.15) reasons.add("Content match (" + Math.round(cosSim * 100) + "%)");
            if (sameCat) reasons.add("Same category: " + catNames.getOrDefault(p.categoryId, ""));
            if (sameBrand) reasons.add("Same brand: " + p.brand);
            if (ratingScore >= 0.85) reasons.add("Top rated (" + p.ratingAvg + "★)");
            if (reasons.isEmpty()) reasons.add("Popular marketplace pick");

            Map<String, Object> card = toProductSummary(p, catNames);
            card.put("similarityScore", BigDecimal.valueOf(Math.min(0.99, finalScore)).setScale(3, RoundingMode.HALF_UP));
            card.put("matchReasons", reasons);
            scored.add(card);
        }

        scored.sort(Comparator.comparing((Map<String, Object> m) -> (BigDecimal) m.get("similarityScore")).reversed());
        return scored.stream().limit(Math.max(1, Math.min(limit, 24))).toList();
    }

    // =====================================================================
    // 2. SMART NATURAL-LANGUAGE SEARCH & INTENT PARSER
    // =====================================================================

    public Map<String, Object> smartSearch(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        String lower = q.toLowerCase(Locale.ROOT);

        BigDecimal maxPrice = extractPrice(lower, "(?:under|below|less than|max|upto|up to)\\s*(?:rs\\.?|inr|₹)?\\s*(\\d+(?:\\.\\d+)?)");
        BigDecimal minPrice = extractPrice(lower, "(?:above|over|more than|min|from)\\s*(?:rs\\.?|inr|₹)?\\s*(\\d+(?:\\.\\d+)?)");
        String detectedColor = KNOWN_COLORS.stream().filter(lower::contains).findFirst().orElse(null);

        Matcher sizeMatcher = Pattern.compile("\\bsize\\s*([a-z0-9]+)\\b").matcher(lower);
        String detectedSize = sizeMatcher.find() ? sizeMatcher.group(1).toUpperCase(Locale.ROOT) : null;

        List<Category> allCats = categories.findAll();
        List<Product> active = products.findByStatusOrderByCreatedAtDesc("ACTIVE").stream()
                .filter(p -> p.approvalStatus == null || "APPROVED".equalsIgnoreCase(p.approvalStatus))
                .toList();
        Map<Long, Long> activeCountByCat = active.stream()
                .filter(p -> p.categoryId != null)
                .collect(Collectors.groupingBy(p -> p.categoryId, Collectors.counting()));
        Category detectedCat = allCats.stream()
                .filter(c -> activeCountByCat.getOrDefault(c.id, 0L) > 0)
                .filter(c -> lower.contains(c.name.toLowerCase(Locale.ROOT))
                        || (c.name.endsWith("s") && lower.contains(c.name.substring(0, c.name.length() - 1).toLowerCase(Locale.ROOT))))
                .max(Comparator.comparingLong(c -> activeCountByCat.getOrDefault(c.id, 0L)))
                .orElse(null);

        List<String> keywords = tokenize(lower);
        Map<Long, String> catNames = allCats.stream().collect(Collectors.toMap(c -> c.id, c -> c.name));
        Map<Long, Map<String, Double>> tfidf = buildTfIdfVectors(active);

        Map<String, Double> queryVec = new HashMap<>();
        for (String kw : keywords) queryVec.merge(kw, 1.0, Double::sum);

        List<Map<String, Object>> results = new ArrayList<>();
        for (Product p : active) {
            if (maxPrice != null && p.price.compareTo(maxPrice) > 0) continue;
            if (minPrice != null && p.price.compareTo(minPrice) < 0) continue;
            if (detectedCat != null && !Objects.equals(detectedCat.id, p.categoryId)) continue;
            if (detectedColor != null && !containsIgnoreCase(p.color, detectedColor) && !containsIgnoreCase(p.name, detectedColor)) continue;
            if (detectedSize != null && !containsIgnoreCase(p.size, detectedSize)) continue;

            double sim = queryVec.isEmpty() ? 0.5 : cosineSimilarity(queryVec, tfidf.getOrDefault(p.id, Map.of()));
            boolean kwHit = keywords.stream().anyMatch(kw ->
                    containsIgnoreCase(p.name, kw) || containsIgnoreCase(p.description, kw)
                            || containsIgnoreCase(p.brand, kw) || containsIgnoreCase(p.fabric, kw)
                            || containsIgnoreCase(p.material, kw) || containsIgnoreCase(p.occasion, kw));
            if (!keywords.isEmpty() && sim == 0 && !kwHit && detectedCat == null) continue;

            Map<String, Object> card = toProductSummary(p, catNames);
            card.put("relevanceScore", BigDecimal.valueOf(Math.max(sim, kwHit ? 0.45 : 0.2)).setScale(3, RoundingMode.HALF_UP));
            results.add(card);
        }

        results.sort(Comparator.comparing((Map<String, Object> m) -> (BigDecimal) m.get("relevanceScore")).reversed());
        Map<String, Object> parsedIntent = new LinkedHashMap<>();
        parsedIntent.put("category", detectedCat == null ? null : detectedCat.name);
        parsedIntent.put("color", detectedColor);
        parsedIntent.put("size", detectedSize);
        parsedIntent.put("minPrice", minPrice);
        parsedIntent.put("maxPrice", maxPrice);
        parsedIntent.put("keywords", keywords);

        return Map.of("query", q, "parsedIntent", parsedIntent, "totalMatches", results.size(), "items", results);
    }

    // =====================================================================
    // 3. DEMAND FORECASTING & RESTOCK PREDICTOR (WMA + OLS Regression)
    // =====================================================================

    public List<Map<String, Object>> demandForecastForSeller(Long sellerId) {
        List<Product> sellerProducts = products.findBySellerIdOrderByCreatedAtDesc(sellerId);
        List<OrderItem> allItems = orderItems.findBySellerId(sellerId);
        Map<Long, ShopOrder> orderMap = orders.findAllById(allItems.stream().map(i -> i.orderId).distinct().toList())
                .stream().collect(Collectors.toMap(o -> o.id, o -> o));

        LocalDate today = LocalDate.now();
        List<Map<String, Object>> out = new ArrayList<>();

        for (Product p : sellerProducts) {
            // Daily sales series for last 14 days
            double[] daily = new double[14];
            int totalOrderQty = 0;
            for (OrderItem oi : allItems) {
                if (!p.id.equals(oi.productId)) continue;
                ShopOrder o = orderMap.get(oi.orderId);
                if (o == null || "CANCELLED".equals(o.status) || o.createdAt == null) continue;
                totalOrderQty += oi.quantity;
                long daysAgo = ChronoUnit.DAYS.between(o.createdAt.toLocalDate(), today);
                if (daysAgo >= 0 && daysAgo < 14) {
                    daily[13 - (int) daysAgo] += oi.quantity;
                }
            }

            // Weighted Moving Average (recent days weighted higher)
            double wmaSum = 0, weightSum = 0;
            for (int i = 0; i < 14; i++) {
                double w = i + 1;
                wmaSum += daily[i] * w;
                weightSum += w;
            }
            double wma = wmaSum / weightSum;

            // OLS Linear Trend Slope
            double slope = linearSlope(daily);
            double predictedDaily = Math.max(0.05, wma + slope * 3.5);
            String confidence;
            if (totalOrderQty >= 10) {
                confidence = "HIGH";
            } else if (totalOrderQty >= 3) {
                confidence = "MEDIUM";
            } else {
                // Fallback baseline from historical soldCount/viewCount velocity clearly marked LOW_HISTORY
                double viewVel = (p.viewCount == null ? 0 : p.viewCount) * 0.02;
                double soldVel = (p.soldCount == null ? 0 : p.soldCount) / 30.0;
                predictedDaily = Math.max(0.1, Math.max(predictedDaily, soldVel + viewVel * 0.5));
                confidence = "LOW_HISTORY";
            }

            int next7 = (int) Math.ceil(predictedDaily * 7);
            int next30 = (int) Math.ceil(predictedDaily * 30);
            int stock = p.stock == null ? 0 : p.stock;
            int daysToOut = predictedDaily > 0 ? (int) Math.floor(stock / predictedDaily) : 999;
            int safetyBuffer = (int) Math.ceil(next7 * 0.5);
            int restock = Math.max(0, next30 + safetyBuffer - stock);

            String risk = stock == 0 || daysToOut <= 5 ? "CRITICAL"
                    : daysToOut <= 14 ? "LOW"
                    : daysToOut > 120 ? "OVERSTOCK" : "HEALTHY";

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("productId", p.id);
            row.put("productName", p.name);
            row.put("sku", p.sku);
            row.put("currentStock", stock);
            row.put("historicalOrderUnits", totalOrderQty);
            row.put("trendSlope", BigDecimal.valueOf(slope).setScale(3, RoundingMode.HALF_UP));
            row.put("predictedDailyDemand", BigDecimal.valueOf(predictedDaily).setScale(2, RoundingMode.HALF_UP));
            row.put("forecastNext7Days", next7);
            row.put("forecastNext30Days", next30);
            row.put("daysUntilStockout", Math.min(daysToOut, 999));
            row.put("recommendedRestockQty", restock);
            row.put("riskLevel", risk);
            row.put("confidence", confidence);
            out.add(row);
        }
        out.sort(Comparator.comparingInt(m -> (Integer) m.get("daysUntilStockout")));
        return out;
    }

    // =====================================================================
    // 4. MULTI-SIGNAL Z-SCORE FRAUD / ANOMALY RISK SCORING (Admin)
    // =====================================================================

    public List<Map<String, Object>> fraudRiskAnalysis() {
        List<ShopOrder> allOrders = orders.findAll();
        if (allOrders.isEmpty()) return List.of();

        double[] totals = allOrders.stream().mapToDouble(o -> o.totalAmount == null ? 0 : o.totalAmount.doubleValue()).toArray();
        double mean = Arrays.stream(totals).average().orElse(0.0);
        double variance = Arrays.stream(totals).map(v -> Math.pow(v - mean, 2)).average().orElse(0.0);
        double std = Math.sqrt(variance);

        Map<Long, List<ShopOrder>> ordersByCust = allOrders.stream()
                .filter(o -> o.customerId != null)
                .collect(Collectors.groupingBy(o -> o.customerId));

        List<Map<String, Object>> out = new ArrayList<>();
        for (ShopOrder o : allOrders) {
            int score = 0;
            List<String> signals = new ArrayList<>();
            double amt = o.totalAmount == null ? 0 : o.totalAmount.doubleValue();

            if (std > 10 && amt > mean + 2.0 * std) {
                score += 35;
                signals.add("HIGH_VALUE_ZSCORE_OUTLIER (₹" + String.format("%.0f", amt) + " vs avg ₹" + String.format("%.0f", mean) + ")");
            }
            if ("FAILED".equals(o.paymentStatus)) {
                score += 25;
                signals.add("FAILED_PAYMENT");
            }
            if ("AWAITING_VERIFICATION".equals(o.paymentStatus)) {
                score += 15;
                signals.add("UNVERIFIED_MANUAL_UPI");
            }
            if (o.customerId != null) {
                List<ShopOrder> custOrds = ordersByCust.getOrDefault(o.customerId, List.of());
                long recent24h = custOrds.stream()
                        .filter(co -> co.createdAt != null && co.createdAt.isAfter(LocalDateTime.now().minusHours(24)))
                        .count();
                if (recent24h >= 4) {
                    score += 25;
                    signals.add("HIGH_VELOCITY_ORDERS (" + recent24h + " in 24h)");
                }
                long cancelled = custOrds.stream().filter(co -> "CANCELLED".equals(co.status)).count();
                if (cancelled >= 2) {
                    score += 15;
                    signals.add("REPEAT_CANCELLATIONS (" + cancelled + ")");
                }
                AppUser cust = users.findById(o.customerId).orElse(null);
                if (cust != null && cust.createdAt != null && cust.createdAt.isAfter(LocalDateTime.now().minusDays(2)) && amt > 5000) {
                    score += 20;
                    signals.add("NEW_ACCOUNT_HIGH_VALUE");
                }
            }
            score = Math.min(100, score);
            String level = score >= 60 ? "HIGH" : score >= 25 ? "MEDIUM" : "LOW";
            if (signals.isEmpty()) signals.add("Normal transaction pattern");

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("orderId", o.id);
            row.put("orderNumber", o.orderNumber);
            row.put("customerName", o.customerName);
            row.put("amount", o.totalAmount);
            row.put("paymentMethod", o.paymentMethod);
            row.put("paymentStatus", o.paymentStatus);
            row.put("riskScore", score);
            row.put("riskLevel", level);
            row.put("signals", signals);
            out.add(row);
        }
        out.sort(Comparator.comparing((Map<String, Object> m) -> (Integer) m.get("riskScore")).reversed());
        return out;
    }

    // =====================================================================
    // 5. DYNAMIC PRICING ADVISOR (Seller)
    // =====================================================================

    public List<Map<String, Object>> priceAdvisorForSeller(Long sellerId) {
        List<Product> all = products.findByStatusOrderByCreatedAtDesc("ACTIVE");
        Map<Long, List<BigDecimal>> catPrices = all.stream()
                .filter(p -> p.categoryId != null && p.price != null)
                .collect(Collectors.groupingBy(p -> p.categoryId, Collectors.mapping(p -> p.price, Collectors.toList())));

        List<Map<String, Object>> out = new ArrayList<>();
        for (Product p : products.findBySellerIdOrderByCreatedAtDesc(sellerId)) {
            List<BigDecimal> peers = p.categoryId == null ? new ArrayList<>() : new ArrayList<>(catPrices.getOrDefault(p.categoryId, List.of()));
            Collections.sort(peers);
            BigDecimal median = peers.isEmpty() ? p.price : peers.get(peers.size() / 2);
            double views = p.viewCount == null ? 0 : p.viewCount;
            double sold = p.soldCount == null ? 0 : p.soldCount;
            double convRate = views > 0 ? (sold / views) : 0;

            String action = "HOLD";
            BigDecimal suggested = p.price;
            String reason = "Price is aligned with category median and demand.";

            if (p.stock != null && p.stock > 40 && convRate < 0.08) {
                action = "CLEARANCE_PROMO";
                suggested = p.price.multiply(new BigDecimal("0.90")).setScale(2, RoundingMode.HALF_UP);
                reason = "High stock (" + p.stock + ") with modest conversion; a 10% promo can accelerate turnover.";
            } else if (p.price.compareTo(median.multiply(new BigDecimal("1.25"))) > 0) {
                action = "COMPETITIVE_DISCOUNT";
                suggested = median.multiply(new BigDecimal("1.08")).setScale(2, RoundingMode.HALF_UP);
                reason = "Priced >25% above category median (₹" + median + "); lowering closer improves click-to-cart rate.";
            } else if (convRate > 0.25 && (p.stock == null || p.stock <= 15) && p.price.compareTo(median) <= 0) {
                action = "SLIGHT_INCREASE";
                suggested = p.price.multiply(new BigDecimal("1.05")).setScale(2, RoundingMode.HALF_UP);
                reason = "Strong conversion & low stock; +5% adjustment protects margin while maintaining velocity.";
            }

            Map<String, Object> m = new LinkedHashMap<>();
            m.put("productId", p.id);
            m.put("productName", p.name);
            m.put("currentPrice", p.price);
            m.put("categoryMedianPrice", median);
            m.put("conversionRatePct", BigDecimal.valueOf(convRate * 100).setScale(1, RoundingMode.HALF_UP));
            m.put("action", action);
            m.put("suggestedPrice", suggested);
            m.put("reason", reason);
            out.add(m);
        }
        return out;
    }

    // =====================================================================
    // 6. LEXICON + NEGATION REVIEW SENTIMENT ANALYSIS (NLP)
    // =====================================================================

    public Map<String, Object> analyzeProductSentiment(Long productId) {
        return analyzeReviews(reviews.findByProductIdOrderByCreatedAtDesc(productId));
    }

    public Map<String, Object> analyzeSellerSentiment(Long sellerId) {
        return analyzeReviews(reviews.findBySellerIdOrderByCreatedAtDesc(sellerId));
    }

    public Map<String, Object> analyzeReviews(List<Review> list) {
        int pos = 0, neu = 0, neg = 0;
        double sum = 0;
        Map<String, Integer> pros = new HashMap<>();
        Map<String, Integer> cons = new HashMap<>();
        List<Map<String, Object>> scoredReviews = new ArrayList<>();

        for (Review r : list) {
            String text = ((r.title == null ? "" : r.title) + " " + (r.comment == null ? "" : r.comment)).toLowerCase(Locale.ROOT);
            String[] words = text.replaceAll("[^a-z0-9\\s]", " ").trim().split("\\s+");
            double score = 0;
            int hits = 0;
            for (int i = 0; i < words.length; i++) {
                String w = words[i];
                double val = POSITIVE_WORDS.contains(w) ? 1.0 : NEGATIVE_WORDS.contains(w) ? -1.0 : 0.0;
                if (val == 0.0) continue;
                boolean negated = (i > 0 && NEGATORS.contains(words[i - 1])) || (i > 1 && NEGATORS.contains(words[i - 2]));
                boolean intensified = (i > 0 && INTENSIFIERS.contains(words[i - 1]));
                if (negated) val = -val * 0.85;
                if (intensified) val *= 1.35;
                score += val;
                hits++;
                if (val > 0) pros.merge(w, 1, Integer::sum);
                else cons.merge(w, 1, Integer::sum);
            }
            // Combine gently with explicit star rating when lexicon matches are sparse
            double ratingBias = r.rating == null ? 0 : (r.rating - 3.0) / 2.0;
            double normalized = hits == 0 ? ratingBias : Math.max(-1.0, Math.min(1.0, (score / hits) * 0.7 + ratingBias * 0.3));
            String label = normalized >= 0.2 ? "POSITIVE" : normalized <= -0.2 ? "NEGATIVE" : "NEUTRAL";
            if ("POSITIVE".equals(label)) pos++;
            else if ("NEGATIVE".equals(label)) neg++;
            else neu++;
            sum += normalized;

            scoredReviews.add(Map.of(
                    "reviewId", r.id,
                    "customerName", r.customerName == null ? "Shopper" : r.customerName,
                    "rating", r.rating == null ? 0 : r.rating,
                    "sentimentLabel", label,
                    "sentimentScore", BigDecimal.valueOf(normalized).setScale(2, RoundingMode.HALF_UP),
                    "comment", r.comment == null ? "" : r.comment));
        }

        double avg = list.isEmpty() ? 0 : sum / list.size();
        int sentimentIndex = (int) Math.round(((avg + 1.0) / 2.0) * 100.0);

        return Map.of(
                "totalReviews", list.size(),
                "positiveCount", pos,
                "neutralCount", neu,
                "negativeCount", neg,
                "sentimentIndex", sentimentIndex,
                "overallLabel", sentimentIndex >= 65 ? "POSITIVE" : sentimentIndex <= 40 ? "NEGATIVE" : "NEUTRAL",
                "topPros", topKeys(pros, 5),
                "topCons", topKeys(cons, 5),
                "reviews", scoredReviews);
    }

    // =====================================================================
    // 7. RFM CUSTOMER SEGMENTATION (Admin ML)
    // =====================================================================

    public Map<String, Object> rfmCustomerSegments() {
        List<AppUser> customers = users.findByRole("CUSTOMER");
        Map<String, Long> dist = new LinkedHashMap<>();
        List<Map<String, Object>> list = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        for (AppUser c : customers) {
            List<ShopOrder> custOrds = orders.findByCustomerIdOrderByCreatedAtDesc(c.id).stream()
                    .filter(o -> !"CANCELLED".equals(o.status)).toList();
            int freq = custOrds.size();
            BigDecimal monetary = custOrds.stream()
                    .map(o -> o.totalAmount == null ? BigDecimal.ZERO : o.totalAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            long recencyDays = custOrds.isEmpty() || custOrds.get(0).createdAt == null ? 999
                    : ChronoUnit.DAYS.between(custOrds.get(0).createdAt, now);

            String segment;
            if (freq == 0) segment = "NEW_SHOPPER";
            else if (recencyDays <= 14 && freq >= 3 && monetary.compareTo(new BigDecimal("5000")) >= 0) segment = "CHAMPIONS";
            else if (recencyDays <= 30 && freq >= 2) segment = "LOYAL";
            else if (recencyDays > 60) segment = "AT_RISK";
            else segment = "ACTIVE_BUYER";

            dist.merge(segment, 1L, Long::sum);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("customerId", c.id);
            row.put("customerName", c.fullName);
            row.put("email", c.email);
            row.put("recencyDays", recencyDays);
            row.put("frequency", freq);
            row.put("monetary", monetary);
            row.put("segment", segment);
            list.add(row);
        }
        return Map.of("distribution", dist, "customers", list);
    }

    // =====================================================================
    // 8. GROUNDED SMART SHOPPING ASSISTANT (Live MySQL Retrieval)
    // =====================================================================

    public Map<String, Object> shoppingAssistant(String message, AppUser currentUser) {
        String msg = message == null ? "" : message.trim();
        String lower = msg.toLowerCase(Locale.ROOT);

        // 1. Order tracking intent
        if (lower.contains("order") || lower.contains("track") || lower.contains("mv-")) {
            if (currentUser == null) {
                return Map.of(
                        "reply", "Please sign in to your Customer account so I can check your live order status and tracking timeline.",
                        "intent", "ORDER_TRACK_AUTH_REQUIRED",
                        "products", List.of(),
                        "actions", List.of(Map.of("label", "Sign In", "url", "/customer.html")));
            }
            List<ShopOrder> myOrds = orders.findByCustomerIdOrderByCreatedAtDesc(currentUser.id);
            if (myOrds.isEmpty()) {
                return Map.of(
                        "reply", "You haven't placed any orders yet. Want me to recommend top-rated products?",
                        "intent", "ORDER_EMPTY",
                        "products", recommend(null, currentUser.id, 4),
                        "actions", List.of(Map.of("label", "Browse Catalog", "url", "/customer.html")));
            }
            ShopOrder latest = myOrds.get(0);
            return Map.of(
                    "reply", "Your latest order **" + latest.orderNumber + "** (₹" + latest.totalAmount + ") is currently **" + latest.status
                            + "** · Payment: **" + latest.paymentStatus + "**.",
                    "intent", "ORDER_STATUS",
                    "products", List.of(),
                    "actions", List.of(
                            Map.of("label", "Track Order", "url", "/orders.html"),
                            Map.of("label", "Download Invoice", "url", "/api/orders/" + latest.id + "/invoice")));
        }

        // 2. Payment / QR / Security policy
        if (lower.contains("qr") || lower.contains("upi") || lower.contains("payment") || lower.contains("pay") || lower.contains("cod")) {
            Map<String, String> cfg = platformSettings.getPublicPaymentConfig();
            return Map.of(
                    "reply", "MivoraShop supports **Dynamic per-order UPI QR** (verified via HMAC-SHA256 webhook), **Official Merchant QR** (admin verified), **Cash on Delivery**, and **Sandbox Gateway**. Standard delivery is ₹"
                            + cfg.get("deliveryCharge") + " (FREE on orders above ₹" + cfg.get("freeDeliveryThreshold") + "). Never share your UPI PIN or OTP.",
                    "intent", "PAYMENT_INFO",
                    "products", List.of(),
                    "actions", List.of(Map.of("label", "Go to Checkout", "url", "/checkout.html")));
        }

        // 3. Returns / refunds / support
        if (lower.contains("return") || lower.contains("refund") || lower.contains("cancel") || lower.contains("support")) {
            return Map.of(
                    "reply", "Unshipped orders can be cancelled immediately from **My Orders** with automatic stock restoration. Delivered orders support 7-day return requests and tracked refunds.",
                    "intent", "RETURNS_INFO",
                    "products", List.of(),
                    "actions", List.of(
                            Map.of("label", "My Orders & Returns", "url", "/orders.html"),
                            Map.of("label", "Raise Ticket", "url", "/support.html")));
        }

        // 4. Recommend / Trending / Best sellers
        if (lower.contains("recommend") || lower.contains("trending") || lower.contains("popular") || lower.contains("best") || lower.contains("deal")) {
            List<Map<String, Object>> recs = recommend(null, currentUser == null ? null : currentUser.id, 4);
            return Map.of(
                    "reply", "Here are the top personalized matches from our live catalog ranked by TF-IDF similarity, ratings, and popularity:",
                    "intent", "RECOMMENDATION",
                    "products", recs,
                    "actions", List.of(Map.of("label", "Explore All Deals", "url", "/customer.html?discounted=true")));
        }

        // 5. Fallback: Smart Natural-Language Product Search
        Map<String, Object> search = smartSearch(msg);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = ((List<Map<String, Object>>) search.get("items")).stream().limit(4).toList();
        String reply = items.isEmpty()
                ? "I couldn't find an exact match for \"" + msg + "\" in our catalog. Try searching like \"saree under 6000\", \"shoes size 9\", or \"wireless headphones\"."
                : "I found " + search.get("totalMatches") + " live match(es) for \"" + msg + "\". Here are the most relevant picks:";
        return Map.of(
                "reply", reply,
                "intent", "SMART_SEARCH",
                "parsedIntent", search.get("parsedIntent"),
                "products", items,
                "actions", List.of(Map.of("label", "Open Full Search", "url", "/customer.html?q=" + java.net.URLEncoder.encode(msg, java.nio.charset.StandardCharsets.UTF_8))));
    }

    // =====================================================================
    // MATH & TOKEN HELPERS
    // =====================================================================

    private Map<Long, Map<String, Double>> buildTfIdfVectors(List<Product> docs) {
        Map<Long, List<String>> tokenized = new HashMap<>();
        Map<String, Integer> df = new HashMap<>();
        for (Product p : docs) {
            String raw = String.join(" ",
                    nz(p.name), nz(p.name), nz(p.brand), nz(p.description),
                    nz(p.color), nz(p.material), nz(p.fabric), nz(p.design), nz(p.occasion));
            List<String> toks = tokenize(raw);
            tokenized.put(p.id, toks);
            for (String t : new HashSet<>(toks)) df.merge(t, 1, Integer::sum);
        }
        int n = Math.max(1, docs.size());
        Map<Long, Map<String, Double>> vectors = new HashMap<>();
        for (Product p : docs) {
            List<String> toks = tokenized.get(p.id);
            Map<String, Integer> tf = new HashMap<>();
            for (String t : toks) tf.merge(t, 1, Integer::sum);
            Map<String, Double> vec = new HashMap<>();
            for (var e : tf.entrySet()) {
                double idf = Math.log((n + 1.0) / (df.getOrDefault(e.getKey(), 0) + 1.0)) + 1.0;
                vec.put(e.getKey(), (1.0 + Math.log(e.getValue())) * idf);
            }
            vectors.put(p.id, vec);
        }
        return vectors;
    }

    private double cosineSimilarity(Map<String, Double> a, Map<String, Double> b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        double dot = 0, normA = 0, normB = 0;
        for (var e : a.entrySet()) {
            normA += e.getValue() * e.getValue();
            Double bv = b.get(e.getKey());
            if (bv != null) dot += e.getValue() * bv;
        }
        for (double v : b.values()) normB += v * v;
        if (normA == 0 || normB == 0) return 0.0;
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private void mergeVec(Map<String, Double> target, Map<String, Double> src, double weight) {
        for (var e : src.entrySet()) target.merge(e.getKey(), e.getValue() * weight, Double::sum);
    }

    private List<String> tokenize(String text) {
        if (text == null || text.isBlank()) return List.of();
        String[] parts = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ").trim().split("\\s+");
        List<String> out = new ArrayList<>();
        for (String p : parts) {
            if (p.length() >= 3 && !STOP_WORDS.contains(p)) out.add(p);
        }
        return out;
    }

    private BigDecimal extractPrice(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        if (m.find()) {
            try { return new BigDecimal(m.group(1)); } catch (NumberFormatException ignored) {}
        }
        return null;
    }

    private double linearSlope(double[] y) {
        int n = y.length;
        double sumX = 0, sumY = 0, sumXY = 0, sumX2 = 0;
        for (int i = 0; i < n; i++) {
            sumX += i; sumY += y[i]; sumXY += i * y[i]; sumX2 += i * i;
        }
        double denom = n * sumX2 - sumX * sumX;
        return denom == 0 ? 0 : (n * sumXY - sumX * sumY) / denom;
    }

    private List<String> topKeys(Map<String, Integer> map, int limit) {
        return map.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(limit).map(Map.Entry::getKey).toList();
    }

    private Map<String, Object> toProductSummary(Product p, Map<Long, String> catNames) {
        AppUser seller = p.sellerId == null ? null : users.findById(p.sellerId).orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id);
        m.put("name", p.name);
        m.put("brand", p.brand);
        m.put("price", p.price);
        m.put("originalPrice", p.originalPrice);
        m.put("discountPercentage", p.discountPercentage);
        m.put("stock", p.stock);
        m.put("imageUrl", p.imageUrl);
        m.put("categoryName", catNames.getOrDefault(p.categoryId, ""));
        m.put("shopName", seller == null ? "" : seller.shopName);
        m.put("ratingAvg", p.ratingAvg == null ? BigDecimal.ZERO : p.ratingAvg);
        m.put("reviewCount", p.reviewCount == null ? 0 : p.reviewCount);
        return m;
    }

    private boolean containsIgnoreCase(String s, String sub) {
        return s != null && sub != null && s.toLowerCase(Locale.ROOT).contains(sub.toLowerCase(Locale.ROOT));
    }

    private String nz(String s) { return s == null ? "" : s; }
}
