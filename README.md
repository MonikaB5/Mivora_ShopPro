# MivoraShop – Multi-vendor Marketplace

Multi-vendor marketplace built with Java 21, Spring Boot, Spring Data JPA, MySQL and HTML/CSS/JavaScript.

## Included working flows

- Separate customer, seller and admin portal pages
- Customer and seller registration and role-directed sign-in
- BCrypt password hashing and session-based login/logout
- Seller applications start as `PENDING`
- Admin bootstrap via environment variables
- Admin approval/rejection and account management
- Public product browsing with category and text filters and product details
- Approved sellers can create/update/unpublish their own products
- Seller image upload (PNG/JPEG, up to 5 MB)
- Customer cart add/update/remove, buy-now, checkout address and order history/details
- Checkout with stock validation, stock decrement and transactional order creation
- COD and simulated-online payment status (no real money is charged)
- Seller dashboard, private order views and commission-adjusted sales reports
- Admin dashboard, user/product/order/category management and seller/customer purchase reports
- Configurable marketplace commission rate (default 5%, configurable with `MARKETPLACE_COMMISSION_RATE`)
- Responsive portal pages served by Spring Boot

This is a tested marketplace foundation; real payment processing, shipment providers, refunds and other production services still require integrations. See `docs/FEATURE_STATUS.md`.

## Requirements

- JDK 21
- Eclipse IDE (Maven integration)
- MySQL Server 8.x and MySQL Workbench
- Internet access for Maven dependencies

## 1. Create database

In MySQL Workbench run `database/schema.sql`. Hibernate creates/updates application tables at startup. Tests use an isolated in-memory H2 database and do not modify the shop database.

## 2. Configure database

Set the MySQL URL, username and password in `src/main/resources/application.properties` to match your local database. The current default URL uses `mivorashop`; `DB_URL` can override it. Never commit your database password.
- URL: `jdbc:mysql://localhost:3306/mivorashop`

## 3. Configure first admin

Set environment variables before starting the application:
- `APP_ADMIN_EMAIL` = your admin email
- `APP_ADMIN_PASSWORD` = a strong password (minimum recommended 12 characters)
- `APP_ADMIN_NAME` = MivoraShop Admin (optional)
- `MARKETPLACE_COMMISSION_RATE` = commission percentage (defaults to `5`)

Windows PowerShell example for the current terminal:
```powershell
$env:APP_ADMIN_EMAIL="admin@example.com"
$env:APP_ADMIN_PASSWORD="ChangeThisToAStrongPassword!"
$env:MARKETPLACE_COMMISSION_RATE="5"
```
The admin is created once if that email does not already exist. There is no hard-coded default admin password.

## 4. Import into Eclipse

1. Extract the ZIP.
2. Eclipse → File → Import → Maven → Existing Maven Projects.
3. Select the extracted `MivoraShop_Complete` directory and Finish.
4. Right-click project → Maven → Update Project.
5. Ensure Project Properties → Java Compiler is 21 and JRE System Library is JavaSE-21.

## 5. Run

Open `src/main/java/com/mivorashop/MivoraShopApplication.java` → Run As → Java Application.
When the console says the application has started, open:

`http://localhost:8080`

Portal pages:
- Storefront Home: `http://localhost:8080/`
- Customer Portal: `http://localhost:8080/customer.html`
- Product Details: `http://localhost:8080/product.html?id=<id>`
- Wishlist & Alerts: `http://localhost:8080/wishlist.html`
- Product Compare: `http://localhost:8080/compare.html`
- Dedicated Checkout & Buy Now: `http://localhost:8080/checkout.html`
- UPI QR & Sandbox Verification: `http://localhost:8080/payment-qr.html?orderId=<id>`
- Order History, Tracking, Returns & Invoices: `http://localhost:8080/orders.html`
- Forgot / Reset Password: `http://localhost:8080/forgot-password.html`
- Notification Center & Support Tickets: `http://localhost:8080/support.html`
- Seller Studio: `http://localhost:8080/seller.html`
- Admin Console: `http://localhost:8080/admin.html`

See `docs/API_DOCUMENTATION.md` and `docs/FEATURE_STATUS.md` for full API documentation and production integration notes.

Additional optional environment variables:
- `DB_USER` / `DB_PASS` / `DB_URL` — MySQL credentials and connection string
- `APP_JWT_SECRET` — HMAC-SHA256 signing secret (min 32 chars; auto-generated per startup if unset)
- `APP_PRODUCT_MODERATION` — `true` to require admin approval for new seller listings (default `false`)
- `APP_RATE_LIMIT_ENABLED` — `true` to rate-limit login/reset/payment endpoints (default `true`)
- `APP_UPI_ID` / `APP_UPI_MERCHANT_NAME` / `APP_UPI_QR_URL` — default UPI QR config (also uploadable directly from Admin Console → QR & Settings)

## 6. Suggested demo flow

1. Register a customer from the customer portal.
2. Apply as a seller from the seller portal.
3. Sign in to the admin portal with the configured admin credentials and approve the seller.
4. Sign in as the approved seller, add products and optionally upload a PNG/JPEG image.
5. Sign in as customer, browse/search products, add to cart or buy now, enter delivery details and place an order.
6. Review order history as customer; sellers can advance single-seller orders from placed to processing, shipped and delivered.
7. Review seller sales reports and use the admin portal to manage mixed-seller orders.

The browser session cookie is used for authentication. Use the same origin (`http://localhost:8080`) for the pages and API.

## Tests

Run all tests with `mvn test`. The suite includes commission-policy tests and Spring MVC integration workflows against an in-memory H2 database. No test account or live MySQL data is required.

## Payment and uploads

- `COD` is cash on delivery.
- `SIMULATED_ONLINE` is a test-only payment simulation. It does not contact a provider or transfer money.
- Seller image files are stored in the configured local upload directory (`APP_UPLOAD_DIR`, default `uploads`). Configure managed object storage and validate files further before a public production deployment.

## API overview

| Method | Endpoint | Access |
|---|---|---|
| POST | `/api/auth/register` | Public; creates CUSTOMER accounts only |
| POST | `/api/auth/seller/register` | Public; creates PENDING seller applications |
| POST | `/api/auth/login` | Public |
| POST | `/api/auth/logout` | Logged-in session |
| GET | `/api/auth/me` | Logged-in session |
| GET | `/api/health` | Public |
| GET | `/api/products` | Public |
| GET | `/api/products/{id}` | Public |
| GET | `/api/categories` | Public |
| PUT | `/api/auth/profile` | Logged-in user |
| POST | `/api/seller/products` | Approved seller |
| PUT | `/api/seller/products/{id}` | Product owner |
| DELETE | `/api/seller/products/{id}` | Product owner |
| GET | `/api/seller/products` | Approved seller |
| GET | `/api/seller/products/{id}` | Product owner |
| POST | `/api/seller/product-images` | Approved seller |
| GET | `/api/seller/orders` | Approved seller |
| PUT | `/api/seller/orders/{id}/status` | Approved seller; order must contain only that seller's products |
| GET | `/api/seller/reports/sales` | Approved seller |
| POST | `/api/cart/items` | Customer |
| GET | `/api/cart` | Customer |
| PUT | `/api/cart/items/{id}` | Cart owner |
| DELETE | `/api/cart/items/{id}` | Cart owner |
| POST | `/api/orders/checkout` | Customer |
| GET | `/api/orders/my-orders` | Customer |
| GET | `/api/orders/my-orders/{id}` | Order owner |
| GET | `/api/admin/sellers/pending` | Admin |
| POST | `/api/admin/sellers/{id}/approve` | Admin |
| GET | `/api/admin/dashboard` | Admin |
| GET | `/api/admin/customers` | Admin |
| PUT | `/api/admin/customers/{id}/status` | Admin |
| GET | `/api/admin/sellers` | Admin |
| PUT | `/api/admin/sellers/{id}/status` | Admin |
| GET | `/api/admin/products` | Admin |
| PUT | `/api/admin/products/{id}/status` | Admin |
| GET/POST | `/api/admin/categories` | Admin |
| PUT/DELETE | `/api/admin/categories/{id}` | Admin |
| GET | `/api/admin/reports/sellers` | Admin |
| GET | `/api/admin/reports/customers` | Admin |
| GET | `/api/admin/transactions/recent` | Admin |
| PUT | `/api/admin/orders/{id}/status` | Admin |
| GET | `/api/admin/orders` | Admin |

## Notes

- Checkout is transactional, validates stock, stores delivery information, records the commission rate/amount per order item, and reduces stock. For high-volume production, add inventory locking and idempotency keys.
- `SIMULATED_ONLINE` is deliberately a simulation. It does not connect to a payment provider or move money.
- Image uploads are local files. Add managed object storage and image moderation before production.
- The marketplace commission percentage is read from `MARKETPLACE_COMMISSION_RATE`; each order item stores the rate and calculated commission used at purchase time.
- Before public production deployment, add CSRF protection appropriate to the frontend/API design, rate limiting, email verification, password reset, stronger audit logging, security tests, and HTTPS.
