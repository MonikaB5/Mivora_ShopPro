# MivoraShop — Complete API Documentation

All API endpoints are served under `/api` with session cookies (`HttpOnly`, `SameSite=Lax`) or optional `Authorization: Bearer <JWT>` header (issued via `X-Auth-Token` response header on login).

## Authentication & Account Security
| Method | Endpoint | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Create CUSTOMER account |
| POST | `/api/auth/seller/register` | Public | Submit SELLER application (`PENDING`) & sync `SellerProfile` |
| POST | `/api/auth/login` | Public | Sign in (BCrypt check, rate-limited, returns `X-Auth-Token` JWT) |
| POST | `/api/auth/logout` | Logged in | Invalidate session |
| GET | `/api/auth/me` | Logged in | Current user details |
| PUT | `/api/auth/profile` | Logged in | Update profile + city/state/postalCode |
| POST | `/api/auth/forgot-password` | Public | Generate single-use SHA-256 hashed reset token (30 min expiry) |
| POST | `/api/auth/reset-password` | Public | Reset password with valid token |
| PUT | `/api/auth/change-password` | Logged in | Change password with current password check |

## Public Catalog & Discovery
| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/health` | Health check |
| GET | `/api/categories` | Active categories with category-specific `specTemplate` |
| GET | `/api/products` | Filterable product list (`q`, `categoryId`, `brand`, `minPrice`, `maxPrice`, `color`, `size`, `minRating`, `inStock`, `featured`, `trending`, `discounted`, `sort`) |
| GET | `/api/products/{id}` | Product summary |
| GET | `/api/catalog/search` | Paginated search (`page`, `sizePage`) with brand/color/size facets |
| GET | `/api/catalog/home-sections` | Featured, latest, trending, best-selling, discounted, recommended, recently viewed |
| GET | `/api/catalog/products/{id}/full` | Full product detail: gallery images, variants, specs, price history, seller metrics, verified reviews, related products |
| GET | `/api/catalog/compare?ids=1,2` | Side-by-side comparison (up to 4 products) |
| GET | `/api/catalog/payment-config` | Public UPI QR image URL, merchant name, UPI ID, delivery rules |

## Customer Features (`CUSTOMER` role)
| Method | Endpoint | Description |
|---|---|---|
| GET / POST / PUT / DELETE | `/api/cart`, `/api/cart/items`, `/api/cart/items/{id}` | Persistent multi-vendor cart with optional variant/color/size |
| POST | `/api/coupons/validate` | Validate coupon code and compute discount & delivery charge |
| POST | `/api/orders/checkout` | Transactional checkout (pessimistic lock, multi-vendor `SellerSubOrder` split, idempotencyKey, `COD`, `UPI_QR`, `SANDBOX_GATEWAY`, `SIMULATED_ONLINE`) |
| GET | `/api/orders/my-orders`, `/api/orders/my-orders/{id}` | Order history & detail (owner-only) |
| GET | `/api/orders/{id}/tracking` | Sub-orders, timeline events, payment, returns & refunds |
| POST | `/api/orders/{id}/cancel` | Cancel unshipped order & restore stock automatically |
| POST | `/api/orders/{id}/returns` | Request return on delivered order |
| GET | `/api/orders/{id}/invoice` | Printable luxury HTML invoice |
| GET / POST / DELETE | `/api/wishlist`, `/api/wishlist/{productId}` | Persistent wishlist |
| POST | `/api/wishlist/{productId}/move-to-cart` | Move wishlist item directly to cart |
| GET / POST / PUT / DELETE | `/api/customer/addresses`, `/api/customer/addresses/{id}` | Multiple saved delivery addresses |
| POST | `/api/customer/addresses/{id}/default` | Set default address |
| POST | `/api/products/{productId}/reviews` | Submit product & seller review (auto-verified against orders) |
| GET / POST | `/api/customer/alerts` | Price-drop & back-in-stock alerts |
| GET | `/api/customer/returns` | Customer return requests |

## Payments & Verification
| Method | Endpoint | Access | Description |
|---|---|---|---|
| GET | `/api/payments/order/{orderId}` | Owner / Admin | Payment state & transaction ledger |
| POST | `/api/payments/upi-qr/{orderId}/submit-reference` | Customer | Submit UTR ref (stays `AWAITING_VERIFICATION` — never auto-confirmed!) |
| POST | `/api/payments/sandbox/{orderId}/create-challenge` | Customer | Generate HMAC-signed sandbox test challenge |
| POST | `/api/payments/sandbox/{orderId}/verify` | Customer | Verify sandbox payment signature (`SANDBOX_VERIFIED_PAID`) or simulate failure |
| POST | `/api/payments/admin/{paymentId}/verify` | Admin | Approve or reject pending UPI QR payments |
| GET | `/api/payments/admin/all` | Admin | Full payment queue & history |

## Seller Studio (`SELLER` approved role)
| Method | Endpoint | Description |
|---|---|---|
| GET / PUT | `/api/seller/profile` | Manage seller/shop profile |
| GET | `/api/seller/dashboard` | Real DB KPIs |
| GET / POST / PUT / DELETE | `/api/seller/products`, `/api/seller/products/{id}` | Owned product management with category-specific specs |
| POST | `/api/seller/product-images` | Secure PNG/JPEG upload (validated dimensions & format, max 5 MB) |
| GET / POST / DELETE | `/api/seller/products/{id}/images`, `/api/seller/products/{id}/variants` | Multi-image gallery & SKU variants |
| GET / POST | `/api/seller/inventory`, `/api/seller/inventory/{id}/adjust`, `/api/seller/inventory/history` | Stock alerts, refill/adjustments, full movement ledger |
| GET | `/api/seller/suborders` | Seller's own split sub-orders |
| PUT | `/api/seller/suborders/{id}/status` | Advance `PENDING → CONFIRMED → PROCESSING → PACKED → SHIPPED → DELIVERED` + tracking/courier |
| GET / PUT | `/api/seller/orders`, `/api/seller/orders/{id}/status` | Privacy-safe legacy order summary & single-seller status updates |
| GET | `/api/seller/analytics?from=&to=` | Daily/weekly/monthly/yearly sales, top/least selling, category & status breakdown |
| GET | `/api/seller/business-reach` | Real aggregated orders & sales by city and state |
| GET | `/api/seller/feedback`, `/api/seller/returns`, `/api/seller/payouts`, `/api/seller/tickets` | Reviews, complaints, returns, payouts |
| GET | `/api/seller/reports/export` | RFC-4180 CSV sales export |

## Admin Console (`ADMIN` role)
| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/admin/overview`, `/api/admin/dashboard` | Complete financial breakdown (gross, refunds, commission, seller earnings, net earnings) |
| GET / PUT | `/api/admin/customers`, `/api/admin/customers/{id}/status` | Customer management |
| GET / PUT / POST | `/api/admin/sellers`, `/api/admin/sellers/detailed`, `/api/admin/sellers/{id}/approve`, `/api/admin/sellers/{id}/status`, `/api/admin/sellers/{id}/commission` | Approvals, performance score, commission overrides |
| GET / PUT | `/api/admin/products`, `/api/admin/products/{id}/status`, `/api/admin/products/{id}/approval` | Catalog & moderation |
| GET / POST / PUT / DELETE | `/api/admin/categories` | Category management |
| GET / POST / DELETE | `/api/admin/coupons` | Coupon rules management |
| GET / PUT | `/api/admin/returns`, `/api/admin/refunds` | Return workflow & refund ledger |
| GET / POST | `/api/admin/payouts` | Record seller settlements |
| GET | `/api/admin/analytics?from=&to=` | Sales, order trends, customer/seller growth, category analytics |
| GET | `/api/admin/audit-logs` | Latest 200 immutable audit events |
| GET / PUT / POST | `/api/admin/settings`, `/api/admin/settings/qr-image` | UPI QR upload & platform settings |
| GET / PUT | `/api/admin/tickets`, `/api/admin/tickets/{id}` | Support ticket resolution |
| GET | `/api/admin/reports/export?type=orders\|sellers\|customers\|finances` | CSV exports |

## Notifications & Support (Authenticated)
| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/notifications`, `/api/notifications/unread-count` | User notifications |
| POST | `/api/notifications/{id}/read`, `/api/notifications/read-all` | Mark notifications read |
| POST / GET | `/api/support/tickets`, `/api/support/my-tickets` | Submit & track support tickets |
