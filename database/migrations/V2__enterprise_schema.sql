-- MivoraShop Enterprise Schema Migration (V2)
-- Non-destructive migration for MySQL 8.x.
-- Hibernate (spring.jpa.hibernate.ddl-auto=update) applies new columns and tables
-- automatically on startup without dropping existing tables or data.
-- Use this script for manual DBA review or staging database provisioning.

USE mivorashop;

CREATE TABLE IF NOT EXISTS product_images (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    image_url VARCHAR(1000) NOT NULL,
    alt_text VARCHAR(200),
    sort_order INT DEFAULT 0,
    is_primary BIT(1) DEFAULT b'0',
    INDEX idx_prod_img_product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS product_variants (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    sku VARCHAR(100),
    color VARCHAR(60),
    size VARCHAR(40),
    material VARCHAR(120),
    price DECIMAL(12,2),
    stock INT NOT NULL DEFAULT 0,
    reserved_stock INT DEFAULT 0,
    image_url VARCHAR(1000),
    active BIT(1) DEFAULT b'1',
    version BIGINT DEFAULT 0,
    INDEX idx_prod_var_product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS addresses (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    label VARCHAR(60) DEFAULT 'Home',
    recipient_name VARCHAR(100) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    street_address VARCHAR(500) NOT NULL,
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    postal_code VARCHAR(20) NOT NULL,
    country VARCHAR(80) DEFAULT 'India',
    is_default BIT(1) DEFAULT b'0',
    created_at DATETIME(6),
    INDEX idx_addr_customer (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS wishlist_items (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    created_at DATETIME(6),
    UNIQUE KEY uk_wishlist_cust_prod (customer_id, product_id),
    INDEX idx_wishlist_customer (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS seller_suborders (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    order_number VARCHAR(40),
    sub_order_number VARCHAR(50) UNIQUE,
    seller_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    subtotal_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    commission_rate DECIMAL(5,2) DEFAULT 0.00,
    commission_amount DECIMAL(12,2) DEFAULT 0.00,
    seller_earnings DECIMAL(12,2) DEFAULT 0.00,
    refund_amount DECIMAL(12,2) DEFAULT 0.00,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    tracking_number VARCHAR(120),
    courier_name VARCHAR(120),
    shipping_city VARCHAR(100),
    shipping_state VARCHAR(100),
    estimated_delivery DATETIME(6),
    created_at DATETIME(6),
    updated_at DATETIME(6),
    INDEX idx_suborder_order (order_id),
    INDEX idx_suborder_seller (seller_id),
    INDEX idx_suborder_customer (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS order_timeline_events (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    sub_order_id BIGINT,
    status VARCHAR(40) NOT NULL,
    note VARCHAR(500),
    actor_role VARCHAR(20),
    actor_name VARCHAR(120),
    created_at DATETIME(6),
    INDEX idx_timeline_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS payments (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    order_number VARCHAR(40),
    customer_id BIGINT NOT NULL,
    method VARCHAR(30) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    currency VARCHAR(10) DEFAULT 'INR',
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    gateway_name VARCHAR(60),
    gateway_order_id VARCHAR(120),
    gateway_payment_id VARCHAR(120),
    utr_reference VARCHAR(120),
    qr_image_url VARCHAR(1000),
    verified_by VARCHAR(120),
    verified_at DATETIME(6),
    failure_reason VARCHAR(500),
    idempotency_key VARCHAR(120),
    created_at DATETIME(6),
    updated_at DATETIME(6),
    INDEX idx_payment_order (order_id),
    INDEX idx_payment_customer (customer_id),
    INDEX idx_payment_idemp (idempotency_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS payment_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    payment_id BIGINT,
    order_id BIGINT NOT NULL,
    transaction_type VARCHAR(30) NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    status VARCHAR(30) NOT NULL,
    reference VARCHAR(150),
    details VARCHAR(500),
    created_at DATETIME(6),
    INDEX idx_pay_tx_payment (payment_id),
    INDEX idx_pay_tx_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS inventory_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    variant_id BIGINT,
    seller_id BIGINT NOT NULL,
    change_type VARCHAR(30) NOT NULL,
    quantity_delta INT NOT NULL,
    stock_before INT,
    stock_after INT,
    reference_order_number VARCHAR(40),
    note VARCHAR(400),
    actor_id BIGINT,
    created_at DATETIME(6),
    INDEX idx_inv_hist_product (product_id),
    INDEX idx_inv_hist_seller (seller_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS inventory_reservations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    variant_id BIGINT,
    customer_id BIGINT NOT NULL,
    order_id BIGINT,
    quantity INT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    expires_at DATETIME(6),
    created_at DATETIME(6),
    INDEX idx_inv_res_product (product_id),
    INDEX idx_inv_res_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS reviews (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    seller_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    customer_name VARCHAR(120),
    order_id BIGINT,
    rating INT NOT NULL,
    seller_rating INT,
    title VARCHAR(180),
    comment VARCHAR(2000),
    verified_purchase BIT(1) DEFAULT b'0',
    created_at DATETIME(6),
    INDEX idx_review_product (product_id),
    INDEX idx_review_seller (seller_id),
    INDEX idx_review_customer (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS coupons (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(60) NOT NULL UNIQUE,
    description VARCHAR(300),
    discount_type VARCHAR(20) NOT NULL DEFAULT 'PERCENT',
    discount_value DECIMAL(12,2) NOT NULL,
    min_order_amount DECIMAL(12,2) DEFAULT 0.00,
    max_discount_amount DECIMAL(12,2),
    usage_limit INT,
    used_count INT DEFAULT 0,
    category_id BIGINT,
    starts_at DATETIME(6),
    expires_at DATETIME(6),
    active BIT(1) DEFAULT b'1',
    created_at DATETIME(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS return_requests (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    order_number VARCHAR(40),
    sub_order_id BIGINT,
    order_item_id BIGINT,
    customer_id BIGINT NOT NULL,
    seller_id BIGINT,
    reason VARCHAR(200) NOT NULL,
    description VARCHAR(1500),
    status VARCHAR(30) NOT NULL DEFAULT 'REQUESTED',
    refund_amount DECIMAL(12,2) DEFAULT 0.00,
    admin_note VARCHAR(1000),
    created_at DATETIME(6),
    updated_at DATETIME(6),
    INDEX idx_ret_order (order_id),
    INDEX idx_ret_customer (customer_id),
    INDEX idx_ret_seller (seller_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS refunds (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    return_request_id BIGINT,
    order_id BIGINT NOT NULL,
    payment_id BIGINT,
    customer_id BIGINT NOT NULL,
    seller_id BIGINT,
    amount DECIMAL(12,2) NOT NULL,
    reason VARCHAR(300),
    status VARCHAR(30) NOT NULL DEFAULT 'PROCESSED',
    reference VARCHAR(120),
    processed_by VARCHAR(120),
    processed_at DATETIME(6),
    created_at DATETIME(6),
    INDEX idx_refund_order (order_id),
    INDEX idx_refund_customer (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS notifications (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    type VARCHAR(40) NOT NULL,
    title VARCHAR(180) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    link_url VARCHAR(300),
    is_read BIT(1) DEFAULT b'0',
    created_at DATETIME(6),
    INDEX idx_notif_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS product_alerts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    alert_type VARCHAR(30) NOT NULL,
    target_price DECIMAL(12,2),
    triggered BIT(1) DEFAULT b'0',
    created_at DATETIME(6),
    triggered_at DATETIME(6),
    INDEX idx_alert_product (product_id),
    INDEX idx_alert_customer (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS recently_viewed (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    customer_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    viewed_at DATETIME(6),
    UNIQUE KEY uk_recent_cust_prod (customer_id, product_id),
    INDEX idx_recent_customer (customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS product_price_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    product_id BIGINT NOT NULL,
    old_price DECIMAL(12,2),
    new_price DECIMAL(12,2) NOT NULL,
    discount_percentage DECIMAL(5,2),
    changed_by BIGINT,
    changed_at DATETIME(6),
    INDEX idx_price_hist_product (product_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS support_tickets (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    ticket_number VARCHAR(40) UNIQUE,
    user_id BIGINT NOT NULL,
    user_role VARCHAR(20),
    order_id BIGINT,
    seller_id BIGINT,
    category VARCHAR(60) DEFAULT 'GENERAL',
    subject VARCHAR(200) NOT NULL,
    message VARCHAR(2000) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'OPEN',
    admin_response VARCHAR(2000),
    created_at DATETIME(6),
    updated_at DATETIME(6),
    INDEX idx_ticket_user (user_id),
    INDEX idx_ticket_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at DATETIME(6) NOT NULL,
    used BIT(1) DEFAULT b'0',
    created_at DATETIME(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS platform_settings (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    setting_key VARCHAR(100) NOT NULL UNIQUE,
    setting_value VARCHAR(2000),
    updated_by BIGINT,
    updated_at DATETIME(6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    actor_id BIGINT,
    actor_email VARCHAR(150),
    actor_role VARCHAR(20),
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(60),
    entity_id VARCHAR(60),
    details VARCHAR(2000),
    ip_address VARCHAR(64),
    created_at DATETIME(6),
    INDEX idx_audit_actor (actor_id),
    INDEX idx_audit_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS seller_payouts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    seller_id BIGINT NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    reference VARCHAR(120),
    status VARCHAR(20) NOT NULL DEFAULT 'PAID',
    note VARCHAR(500),
    processed_by BIGINT,
    created_at DATETIME(6),
    paid_at DATETIME(6),
    INDEX idx_payout_seller (seller_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
