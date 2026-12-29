# MivoraShop — Enterprise Feature Status

All features implemented as pure Full Stack Java / Spring Boot / JPA / Hibernate / MySQL / HTML-CSS-JS. **Zero AI/ML.**

## Completed & Integrated

- Luxury Emerald Green (`#064E3B`), Champagne Gold (`#C6A15B`), Ivory (`#F5F0E6`), White (`#FFFFFF`) theme with Outfit + Inter typography
- Dedicated separate-page navigation: `index.html`, `customer.html`, `product.html`, `checkout.html`, `payment-qr.html`, `orders.html`, `wishlist.html`, `compare.html`, `forgot-password.html`, `support.html`, `seller.html`, `admin.html`
- Preserved all existing tables, records, entities, APIs, error messages, and privacy rules
- Customer registration/login/logout, BCrypt hashing, forgot/reset password (SHA-256 hashed single-use token), JWT bearer support alongside session cookies, rate limiting, security headers
- Catalog discovery sections (featured, latest, trending, best-selling, special offers, recommended, recently viewed) + faceted search/filter/sort/pagination + product comparison
- Category-specific specifications (Shoes, Sarees, Clothing, etc.), multi-image gallery, SKU variants, price history, price-drop & back-in-stock alerts
- Persistent wishlist (add/remove/move-to-cart), multi-vendor cart, dedicated Buy Now checkout, multiple saved delivery addresses, coupon validation
- Transactional checkout with **pessimistic row locking** (`findByIdForUpdate`) + `@Version` optimistic locking, **idempotency keys**, and **multi-vendor sub-order splitting**
- Payments: `COD`, `UPI_QR` (admin-uploaded QR image + UTR reference kept `AWAITING_VERIFICATION` until verified), `SANDBOX_GATEWAY` (SHA-256 challenge/signature verification), and backward-compatible `SIMULATED_ONLINE`
- Order tracking timeline, cancellation with automatic stock restoration, return requests, refunds ledger, printable HTML invoice
- Seller Studio: dashboard, products, variants, gallery images, inventory ledger & low/out-of-stock alerts, sub-order pipeline (`PENDING → CONFIRMED → PROCESSING → PACKED → SHIPPED → DELIVERED` with courier/tracking), date-range analytics charts, real DB-aggregated Business Reach by city/state, feedback, payouts, CSV export
- Admin Console: financial overview (gross, refunds, commission, seller earnings, net), customer & seller management, commission overrides, seller performance scoring, product moderation, UPI QR upload & platform settings, payment verification queue, coupons, returns/refunds, payouts, growth/revenue analytics, audit logs, support tickets, CSV exports

## Known Production Integration Steps (Not Faked)

- **Real Payment Gateway Webhooks:** `SANDBOX_GATEWAY` and `UPI_QR` verification are implemented cleanly without faking real bank transfers. Connect Razorpay/Cashfree/Stripe live keys + webhook HMAC secret before accepting real customer money.
- **SMTP Email Relay:** Notifications are persisted in the `notifications` table and logged via structured `[NOTIFICATION_OUTBOX]` logs. Add `spring-boot-starter-mail` + SMTP credentials for real outbound email delivery.
- **Object Storage:** Uploaded product & QR images are stored locally under `app.upload-dir` (`uploads/`). Move to S3 / GCS for multi-instance cloud deployment.
- **MySQL Credentials:** Externalize `spring.datasource.username` / `password` via environment variables (`DB_USER`, `DB_PASS`) before deploying to production.
- **Live Admin Credentials:** Set `APP_ADMIN_EMAIL` and `APP_ADMIN_PASSWORD` environment variables before starting.
- **Dev Reset Token Exposure:** `app.auth.expose-dev-reset-token` defaults to `false` (tokens are recorded in Notification Center and server logs, never leaked publicly in API responses).
