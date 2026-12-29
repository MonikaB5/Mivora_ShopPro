package com.mivorashop.service;

import com.mivorashop.entity.Coupon;
import com.mivorashop.repository.CouponRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

@Service
public class CouponService {

    private final CouponRepository coupons;

    public CouponService(CouponRepository coupons) {
        this.coupons = coupons;
    }

    public record CouponResult(Coupon coupon, BigDecimal discountAmount) {}

    public CouponResult validateAndCompute(String code, BigDecimal subtotal) {
        if (code == null || code.isBlank()) {
            return new CouponResult(null, BigDecimal.ZERO);
        }
        Coupon coupon = coupons.findByCodeIgnoreCase(code.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid coupon code"));
        if (!Boolean.TRUE.equals(coupon.active)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This coupon is no longer active");
        }
        LocalDateTime now = LocalDateTime.now();
        if (coupon.startsAt != null && now.isBefore(coupon.startsAt)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This coupon is not active yet");
        }
        if (coupon.expiresAt != null && now.isAfter(coupon.expiresAt)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This coupon has expired");
        }
        if (coupon.usageLimit != null && (coupon.usedCount == null ? 0 : coupon.usedCount) >= coupon.usageLimit) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Coupon usage limit has been reached");
        }
        BigDecimal minOrder = coupon.minOrderAmount == null ? BigDecimal.ZERO : coupon.minOrderAmount;
        if (subtotal.compareTo(minOrder) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Minimum order amount of ₹" + minOrder + " required for coupon " + coupon.code);
        }
        BigDecimal discount;
        if ("FIXED".equalsIgnoreCase(coupon.discountType)) {
            discount = coupon.discountValue;
        } else {
            discount = subtotal.multiply(coupon.discountValue)
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        }
        if (coupon.maxDiscountAmount != null && discount.compareTo(coupon.maxDiscountAmount) > 0) {
            discount = coupon.maxDiscountAmount;
        }
        if (discount.compareTo(subtotal) > 0) {
            discount = subtotal;
        }
        return new CouponResult(coupon, discount.setScale(2, RoundingMode.HALF_UP));
    }

    public void markUsed(Coupon coupon) {
        if (coupon == null) return;
        coupon.usedCount = (coupon.usedCount == null ? 0 : coupon.usedCount) + 1;
        coupons.save(coupon);
    }
}
