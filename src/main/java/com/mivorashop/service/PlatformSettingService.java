package com.mivorashop.service;

import com.mivorashop.entity.PlatformSetting;
import com.mivorashop.repository.PlatformSettingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class PlatformSettingService {

    public static final String UPI_QR_IMAGE_URL = "UPI_QR_IMAGE_URL";
    public static final String UPI_ID = "UPI_ID";
    public static final String UPI_MERCHANT_NAME = "UPI_MERCHANT_NAME";
    public static final String FREE_DELIVERY_THRESHOLD = "FREE_DELIVERY_THRESHOLD";
    public static final String DELIVERY_CHARGE = "DELIVERY_CHARGE";
    public static final String PRODUCT_MODERATION_ENABLED = "PRODUCT_MODERATION_ENABLED";

    private final PlatformSettingRepository settings;
    private final String defaultQrUrl;
    private final String defaultUpiId;
    private final String defaultMerchantName;
    private final String defaultModeration;

    public PlatformSettingService(
            PlatformSettingRepository settings,
            @Value("${app.payment.qr-image-url:/upi-qr-placeholder.svg}") String defaultQrUrl,
            @Value("${app.payment.upi-id:}") String defaultUpiId,
            @Value("${app.payment.merchant-name:MivoraShop}") String defaultMerchantName,
            @Value("${app.product-moderation:false}") String defaultModeration) {
        this.settings = settings;
        this.defaultQrUrl = defaultQrUrl;
        this.defaultUpiId = defaultUpiId;
        this.defaultMerchantName = defaultMerchantName;
        this.defaultModeration = defaultModeration;
    }

    public String get(String key, String fallback) {
        return settings.findBySettingKey(key)
                .map(s -> s.settingValue)
                .filter(v -> v != null && !v.isBlank())
                .orElse(fallback);
    }

    public void set(String key, String value, Long adminId) {
        PlatformSetting s = settings.findBySettingKey(key)
                .orElseGet(() -> new PlatformSetting(key, value, adminId));
        s.settingValue = value;
        s.updatedBy = adminId;
        s.updatedAt = LocalDateTime.now();
        settings.save(s);
    }

    public BigDecimal getDecimal(String key, BigDecimal fallback) {
        try {
            return new BigDecimal(get(key, fallback.toPlainString()));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public boolean isProductModerationEnabled() {
        return Boolean.parseBoolean(get(PRODUCT_MODERATION_ENABLED, defaultModeration));
    }

    public BigDecimal calculateDeliveryCharge(BigDecimal subtotalAfterDiscount) {
        BigDecimal threshold = getDecimal(FREE_DELIVERY_THRESHOLD, new BigDecimal("999.00"));
        BigDecimal charge = getDecimal(DELIVERY_CHARGE, new BigDecimal("49.00"));
        if (subtotalAfterDiscount == null || subtotalAfterDiscount.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        return subtotalAfterDiscount.compareTo(threshold) >= 0 ? BigDecimal.ZERO : charge;
    }

    public Map<String, String> getPublicPaymentConfig() {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("qrImageUrl", get(UPI_QR_IMAGE_URL, defaultQrUrl));
        map.put("upiId", get(UPI_ID, defaultUpiId));
        map.put("merchantName", get(UPI_MERCHANT_NAME, defaultMerchantName));
        map.put("freeDeliveryThreshold", get(FREE_DELIVERY_THRESHOLD, "999.00"));
        map.put("deliveryCharge", get(DELIVERY_CHARGE, "49.00"));
        return map;
    }

    public Map<String, String> getAllAdminSettings() {
        Map<String, String> map = new LinkedHashMap<>(getPublicPaymentConfig());
        map.put("productModerationEnabled", String.valueOf(isProductModerationEnabled()));
        return map;
    }
}
