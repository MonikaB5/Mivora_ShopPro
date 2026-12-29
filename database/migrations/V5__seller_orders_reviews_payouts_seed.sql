-- MivoraShop V5: Idempotent Orders, Sub-Orders, Payments, Timeline, Reviews, Payouts, Returns & Inventory History
-- Safe to re-run: checks unique order_number / reference / review key before inserting.
USE mivorashop;

DROP PROCEDURE IF EXISTS seed_mv_order;
DELIMITER $$
CREATE PROCEDURE seed_mv_order(
    IN p_ord_no VARCHAR(40),
    IN p_cust_id BIGINT,
    IN p_cust_name VARCHAR(100),
    IN p_prod_id BIGINT,
    IN p_qty INT,
    IN p_city VARCHAR(100),
    IN p_state VARCHAR(100),
    IN p_zip VARCHAR(20),
    IN p_pay_method VARCHAR(30),
    IN p_pay_status VARCHAR(30),
    IN p_ord_status VARCHAR(30),
    IN p_sub_status VARCHAR(30),
    IN p_days_ago INT,
    IN p_courier VARCHAR(100),
    IN p_track VARCHAR(100)
)
BEGIN
    DECLARE v_order_id BIGINT;
    DECLARE v_sub_id BIGINT;
    DECLARE v_pay_id BIGINT;
    DECLARE v_seller_id BIGINT;
    DECLARE v_prod_name VARCHAR(180);
    DECLARE v_price DECIMAL(12,2);
    DECLARE v_line_total DECIMAL(12,2);
    DECLARE v_comm DECIMAL(12,2);
    DECLARE v_net DECIMAL(12,2);
    DECLARE v_dt DATETIME(6);
    DECLARE v_stock INT;

    IF NOT EXISTS (SELECT 1 FROM shop_orders WHERE order_number = p_ord_no)
       AND EXISTS (SELECT 1 FROM products WHERE id = p_prod_id)
       AND EXISTS (SELECT 1 FROM app_users WHERE id = p_cust_id) THEN

        SELECT seller_id, name, price, stock INTO v_seller_id, v_prod_name, v_price, v_stock
        FROM products WHERE id = p_prod_id;

        SET v_line_total = ROUND(v_price * p_qty, 2);
        SET v_comm = ROUND(v_line_total * 0.05, 2);
        SET v_net = v_line_total - v_comm;
        SET v_dt = DATE_SUB(NOW(), INTERVAL p_days_ago DAY);

        INSERT INTO shop_orders (order_number, customer_id, customer_name, subtotal_amount, discount_amount, delivery_charge, total_amount, commission_amount, shipping_name, shipping_phone, shipping_address, shipping_city, shipping_state, shipping_postal_code, shipping_country, payment_method, payment_status, payment_reference, status, created_at)
        VALUES (p_ord_no, p_cust_id, p_cust_name, v_line_total, 0.00, 0.00, v_line_total, v_comm, p_cust_name, '9840012345', CONCAT('12 Main Road, ', p_city), p_city, p_state, p_zip, 'India', p_pay_method, p_pay_status, CONCAT('REF-', p_ord_no), p_ord_status, v_dt);
        SET v_order_id = LAST_INSERT_ID();

        INSERT INTO seller_suborders (order_id, order_number, sub_order_number, seller_id, customer_id, subtotal_amount, commission_rate, commission_amount, seller_earnings, refund_amount, status, courier_name, tracking_number, shipping_city, shipping_state, estimated_delivery, created_at, updated_at)
        VALUES (v_order_id, p_ord_no, CONCAT(p_ord_no, '-S1'), v_seller_id, p_cust_id, v_line_total, 5.00, v_comm, v_net, 0.00, p_sub_status, p_courier, p_track, p_city, p_state, DATE_ADD(v_dt, INTERVAL 5 DAY), v_dt, v_dt);
        SET v_sub_id = LAST_INSERT_ID();

        INSERT INTO order_items (order_id, sub_order_id, product_id, seller_id, product_name, unit_price, quantity, line_total, commission_rate, commission_amount, seller_net_amount, fulfillment_status, price)
        VALUES (v_order_id, v_sub_id, p_prod_id, v_seller_id, v_prod_name, v_price, p_qty, v_line_total, 5.00, v_comm, v_net, p_sub_status, v_price);

        INSERT INTO payments (order_id, order_number, customer_id, method, amount, currency, status, gateway_name, gateway_order_id, gateway_payment_id, verified_by, verified_at, created_at, updated_at)
        VALUES (v_order_id, p_ord_no, p_cust_id, p_pay_method, v_line_total, 'INR', p_pay_status, p_pay_method, CONCAT('GW-', p_ord_no), CONCAT('TXN-', p_ord_no), IF(p_pay_status='VERIFIED_PAID','MIVORA_WEBHOOK',NULL), IF(p_pay_status='VERIFIED_PAID',v_dt,NULL), v_dt, v_dt);
        SET v_pay_id = LAST_INSERT_ID();

        INSERT INTO payment_transactions (payment_id, order_id, transaction_type, amount, status, reference, details, created_at)
        VALUES (v_pay_id, v_order_id, 'CHARGE', v_line_total, p_pay_status, CONCAT('EVT-', p_ord_no), CONCAT('Order paid via ', p_pay_method), v_dt);

        INSERT INTO order_timeline_events (order_id, sub_order_id, status, note, actor_role, actor_name, created_at)
        VALUES (v_order_id, v_sub_id, p_sub_status, CONCAT('Order ', p_ord_no, ' updated to ', p_sub_status), 'SELLER', 'Seller Studio', v_dt);

        INSERT INTO inventory_history (product_id, seller_id, change_type, quantity_delta, stock_before, stock_after, reference_order_number, note, actor_id, created_at)
        VALUES (p_prod_id, v_seller_id, 'SALE', -p_qty, v_stock + p_qty, v_stock, p_ord_no, 'Customer order fulfillment', p_cust_id, v_dt);
    END IF;
END$$
DELIMITER ;

-- === USER SELLER 7: balu@gmail.com (XYZ shop) — 6 orders across cities & dates ===
CALL seed_mv_order('MV-SEED-0001', 1, 'Moni',     38, 2, 'Chennai',   'Tamil Nadu',  '600001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  24, 'BlueDart', 'BD-10001');
CALL seed_mv_order('MV-SEED-0002', 2, 'Monika B', 39, 3, 'Bengaluru', 'Karnataka',   '560001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  16, 'Delhivery','DL-10002');
CALL seed_mv_order('MV-SEED-0003', 3, 'moon',     40, 2, 'Mumbai',    'Maharashtra', '400001', 'COD',            'PENDING',       'SHIPPED',    'SHIPPED',     9, 'BlueDart', 'BD-10003');
CALL seed_mv_order('MV-SEED-0004', 4, 'nila',     38, 1, 'Hyderabad', 'Telangana',   '500001', 'UPI_QR',         'VERIFIED_PAID', 'PROCESSING', 'PACKED',      4, NULL, NULL);
CALL seed_mv_order('MV-SEED-0005', 5, 'yuva',     39, 2, 'Kochi',     'Kerala',      '682016', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'PLACED',     'CONFIRMED',   1, NULL, NULL);
CALL seed_mv_order('MV-SEED-0006', 6, 'Nila M',   38, 1, 'Coimbatore','Tamil Nadu',  '641001', 'COD',            'PENDING',       'PLACED',     'PENDING',     0, NULL, NULL);

-- === USER SELLER 15: janu@gmail.com (Balu Home & Crafts) — 6 orders ===
CALL seed_mv_order('MV-SEED-0007', 8, 'Monika B', 41, 1, 'Chennai',   'Tamil Nadu',  '600018', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  22, 'BlueDart', 'BD-10007');
CALL seed_mv_order('MV-SEED-0008', 1, 'Moni',     42, 1, 'Pune',      'Maharashtra', '411001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  13, 'DTDC',     'DT-10008');
CALL seed_mv_order('MV-SEED-0009', 2, 'Monika B', 37, 4, 'Bengaluru', 'Karnataka',   '560038', 'UPI_QR',         'VERIFIED_PAID', 'SHIPPED',    'SHIPPED',     7, 'Delhivery','DL-10009');
CALL seed_mv_order('MV-SEED-0010', 3, 'moon',     41, 1, 'New Delhi', 'Delhi',       '110001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'PROCESSING', 'PROCESSING',  3, NULL, NULL);
CALL seed_mv_order('MV-SEED-0011', 4, 'nila',     37, 2, 'Madurai',   'Tamil Nadu',  '625001', 'COD',            'PENDING',       'PLACED',     'PENDING',     1, NULL, NULL);
CALL seed_mv_order('MV-SEED-0012', 5, 'yuva',     42, 1, 'Jaipur',    'Rajasthan',   '302001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'PLACED',     'CONFIRMED',   0, NULL, NULL);

-- === USER SELLER 16: sakthi@gmail.com (Sakthi Home & Crafts) — 6 orders ===
CALL seed_mv_order('MV-SEED-0013', 6, 'Nila M',   43, 2, 'Chennai',   'Tamil Nadu',  '600020', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  21, 'BlueDart', 'BD-10013');
CALL seed_mv_order('MV-SEED-0014', 8, 'Monika B', 44, 1, 'Bengaluru', 'Karnataka',   '560001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  14, 'Delhivery','DL-10014');
CALL seed_mv_order('MV-SEED-0015', 1, 'Moni',     45, 3, 'Hyderabad', 'Telangana',   '500034', 'COD',            'PENDING',       'SHIPPED',    'SHIPPED',     6, 'BlueDart', 'BD-10015');
CALL seed_mv_order('MV-SEED-0016', 2, 'Monika B', 43, 1, 'Kolkata',   'West Bengal', '700016', 'UPI_QR',         'VERIFIED_PAID', 'PROCESSING', 'PACKED',      3, NULL, NULL);
CALL seed_mv_order('MV-SEED-0017', 3, 'moon',     44, 2, 'Ahmedabad', 'Gujarat',     '380009', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'PLACED',     'CONFIRMED',   1, NULL, NULL);
CALL seed_mv_order('MV-SEED-0018', 4, 'nila',     45, 2, 'Trichy',    'Tamil Nadu',  '620001', 'COD',            'PENDING',       'PLACED',     'PENDING',     0, NULL, NULL);

-- === TOP SAMPLE SELLERS (17..26) — 18 realistic orders ===
CALL seed_mv_order('MV-SEED-0019', 1, 'Moni',      1, 3, 'Chennai',   'Tamil Nadu',  '600001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  26, 'BlueDart', 'BD-10019');
CALL seed_mv_order('MV-SEED-0020', 2, 'Monika B', 31, 2, 'Bengaluru', 'Karnataka',   '560001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  12, 'Delhivery','DL-10020');
CALL seed_mv_order('MV-SEED-0021', 3, 'moon',      1, 1, 'Mumbai',    'Maharashtra', '400001', 'UPI_QR',         'VERIFIED_PAID', 'SHIPPED',    'SHIPPED',     5, 'BlueDart', 'BD-10021');
CALL seed_mv_order('MV-SEED-0022', 4, 'nila',     31, 1, 'Pune',      'Maharashtra', '411004', 'COD',            'PENDING',       'PLACED',     'PENDING',     0, NULL, NULL);
CALL seed_mv_order('MV-SEED-0023', 5, 'yuva',      6, 2, 'Mumbai',    'Maharashtra', '400050', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  19, 'DTDC',     'DT-10023');
CALL seed_mv_order('MV-SEED-0024', 6, 'Nila M',   32, 1, 'New Delhi', 'Delhi',       '110001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'SHIPPED',    'SHIPPED',     4, 'BlueDart', 'BD-10024');
CALL seed_mv_order('MV-SEED-0025', 8, 'Monika B',  2, 1, 'Bengaluru', 'Karnataka',   '560038', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  15, 'Delhivery','DL-10025');
CALL seed_mv_order('MV-SEED-0026', 1, 'Moni',     33, 1, 'Chennai',   'Tamil Nadu',  '600004', 'COD',            'PENDING',       'PROCESSING', 'PROCESSING',  2, NULL, NULL);
CALL seed_mv_order('MV-SEED-0027', 2, 'Monika B',  5, 1, 'New Delhi', 'Delhi',       '110003', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  11, 'BlueDart', 'BD-10027');
CALL seed_mv_order('MV-SEED-0028', 3, 'moon',     34, 1, 'Jaipur',    'Rajasthan',   '302004', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'PLACED',     'CONFIRMED',   1, NULL, NULL);
CALL seed_mv_order('MV-SEED-0029', 4, 'nila',      9, 2, 'Hyderabad', 'Telangana',   '500001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  18, 'Delhivery','DL-10029');
CALL seed_mv_order('MV-SEED-0030', 5, 'yuva',      8, 1, 'Pune',      'Maharashtra', '411001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  10, 'BlueDart', 'BD-10030');
CALL seed_mv_order('MV-SEED-0031', 6, 'Nila M',    3, 1, 'Chennai',   'Tamil Nadu',  '600017', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  20, 'BlueDart', 'BD-10031');
CALL seed_mv_order('MV-SEED-0032', 8, 'Monika B',  3, 1, 'Kochi',     'Kerala',      '682016', 'UPI_QR',         'VERIFIED_PAID', 'SHIPPED',    'SHIPPED',     3, 'DTDC',     'DT-10032');
CALL seed_mv_order('MV-SEED-0033', 1, 'Moni',      4, 1, 'Jaipur',    'Rajasthan',   '302001', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  17, 'BlueDart', 'BD-10033');
CALL seed_mv_order('MV-SEED-0034', 2, 'Monika B',  7, 1, 'Kolkata',   'West Bengal', '700016', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',   8, 'BlueDart', 'BD-10034');
CALL seed_mv_order('MV-SEED-0035', 3, 'moon',     10, 1, 'Ahmedabad', 'Gujarat',     '380009', 'DYNAMIC_UPI_QR', 'VERIFIED_PAID', 'DELIVERED',  'DELIVERED',  13, 'Delhivery','DL-10035');
CALL seed_mv_order('MV-SEED-0036', 4, 'nila',     10, 1, 'Mumbai',    'Maharashtra', '400050', 'UPI_QR',         'AWAITING_VERIFICATION', 'PAYMENT_PENDING', 'PAYMENT_PENDING', 0, NULL, NULL);

DROP PROCEDURE IF EXISTS seed_mv_order;

-- === SEED VERIFIED CUSTOMER REVIEWS (Positive, Neutral & Constructive Negative for NLP Sentiment) ===
INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 38, 7, 1, 'Moni', 5, 5, 'Stunning ceramic finish', 'Excellent quality stoneware, very smooth matte glaze and fast packaging!', b'1', DATE_SUB(NOW(), INTERVAL 18 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=38 AND customer_id=1);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 39, 7, 2, 'Monika B', 5, 5, 'Lovely gilded notebook', 'Really premium paper quality, love the gold ribbon bookmark and leather cover.', b'1', DATE_SUB(NOW(), INTERVAL 12 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=39 AND customer_id=2);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 40, 7, 3, 'moon', 2, 3, 'Slow delivery', 'Honey tastes good, however delivery was late and outer box was slightly damaged.', b'1', DATE_SUB(NOW(), INTERVAL 6 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=40 AND customer_id=3);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 41, 15, 8, 'Monika B', 5, 5, 'Royal emerald zari saree', 'Beautiful authentic silk drape, amazing finish and worth every rupee!', b'1', DATE_SUB(NOW(), INTERVAL 17 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=41 AND customer_id=8);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 42, 15, 1, 'Moni', 4, 4, 'Stylish everyday tote', 'Very stylish and durable handbag with great compartments.', b'1', DATE_SUB(NOW(), INTERVAL 10 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=42 AND customer_id=1);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 37, 15, 2, 'Monika B', 4, 5, 'Comfortable kurti', 'Soft fabric and comfortable fit for daily wear.', b'1', DATE_SUB(NOW(), INTERVAL 5 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=37 AND customer_id=2);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 43, 16, 6, 'Nila M', 5, 5, 'Glowing botanical serum', 'Love how smooth and lightweight this serum feels. Amazing quality!', b'1', DATE_SUB(NOW(), INTERVAL 15 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=43 AND customer_id=6);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 44, 16, 8, 'Monika B', 5, 5, 'Elegant brew carafe', 'Gorgeous emerald ceramic brewer, super fast delivery and careful packing.', b'1', DATE_SUB(NOW(), INTERVAL 9 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=44 AND customer_id=8);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 1, 17, 1, 'Moni', 5, 5, 'Smooth executive pen', 'Really smooth ink flow, crisp weight and elegant champagne gold trim.', b'1', DATE_SUB(NOW(), INTERVAL 20 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=1 AND customer_id=1);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 31, 17, 2, 'Monika B', 4, 4, 'Classic fountain pen', 'Nice luxury pen, looks stunning on my desk.', b'1', DATE_SUB(NOW(), INTERVAL 8 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=31 AND customer_id=2);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 3, 23, 6, 'Nila M', 5, 5, 'Wedding showstopper saree', 'Authentic Kanjeevaram silk, rich emerald color and brilliant gold border!', b'1', DATE_SUB(NOW(), INTERVAL 14 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=3 AND customer_id=6);

INSERT INTO reviews (product_id, seller_id, customer_id, customer_name, rating, seller_rating, title, comment, verified_purchase, created_at)
SELECT 2, 19, 8, 'Monika B', 5, 5, 'Super comfortable sneakers', 'Perfect fit, soft leather and durable sole. Highly recommend!', b'1', DATE_SUB(NOW(), INTERVAL 11 DAY)
WHERE NOT EXISTS (SELECT 1 FROM reviews WHERE product_id=2 AND customer_id=8);

-- === SEED SELLER PAYOUT SETTLEMENTS ===
INSERT INTO seller_payouts (seller_id, amount, reference, status, note, processed_by, created_at, paid_at)
SELECT 7, 5000.00, 'NEFT-MV-SET-701', 'PAID', 'Monthly settlement payout', 27, DATE_SUB(NOW(), INTERVAL 10 DAY), DATE_SUB(NOW(), INTERVAL 10 DAY)
WHERE NOT EXISTS (SELECT 1 FROM seller_payouts WHERE reference='NEFT-MV-SET-701');

INSERT INTO seller_payouts (seller_id, amount, reference, status, note, processed_by, created_at, paid_at)
SELECT 15, 6500.00, 'NEFT-MV-SET-1501', 'PAID', 'Monthly settlement payout', 27, DATE_SUB(NOW(), INTERVAL 8 DAY), DATE_SUB(NOW(), INTERVAL 8 DAY)
WHERE NOT EXISTS (SELECT 1 FROM seller_payouts WHERE reference='NEFT-MV-SET-1501');

INSERT INTO seller_payouts (seller_id, amount, reference, status, note, processed_by, created_at, paid_at)
SELECT 16, 4000.00, 'NEFT-MV-SET-1601', 'PAID', 'Monthly settlement payout', 27, DATE_SUB(NOW(), INTERVAL 7 DAY), DATE_SUB(NOW(), INTERVAL 7 DAY)
WHERE NOT EXISTS (SELECT 1 FROM seller_payouts WHERE reference='NEFT-MV-SET-1601');

INSERT INTO seller_payouts (seller_id, amount, reference, status, note, processed_by, created_at, paid_at)
SELECT 17, 4500.00, 'NEFT-MV-SET-1701', 'PAID', 'Monthly settlement payout', 27, DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY)
WHERE NOT EXISTS (SELECT 1 FROM seller_payouts WHERE reference='NEFT-MV-SET-1701');

INSERT INTO seller_payouts (seller_id, amount, reference, status, note, processed_by, created_at, paid_at)
SELECT 23, 5000.00, 'NEFT-MV-SET-2301', 'PAID', 'Monthly settlement payout', 27, DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY)
WHERE NOT EXISTS (SELECT 1 FROM seller_payouts WHERE reference='NEFT-MV-SET-2301');

-- === SEED RETURN REQUESTS ===
INSERT INTO return_requests (order_id, order_number, sub_order_id, customer_id, seller_id, reason, description, status, refund_amount, admin_note, created_at, updated_at)
SELECT o.id, o.order_number, s.id, o.customer_id, s.seller_id, 'Outer box slightly damaged', 'Product intact, requesting replacement box inspection.', 'REQUESTED', o.total_amount, 'Awaiting pickup review', DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY)
FROM shop_orders o JOIN seller_suborders s ON s.order_id = o.id
WHERE o.order_number = 'MV-SEED-0001' AND NOT EXISTS (SELECT 1 FROM return_requests WHERE order_number = 'MV-SEED-0001');

INSERT INTO return_requests (order_id, order_number, sub_order_id, customer_id, seller_id, reason, description, status, refund_amount, admin_note, created_at, updated_at)
SELECT o.id, o.order_number, s.id, o.customer_id, s.seller_id, 'Size exchange requested', 'Would prefer a larger strap fit.', 'APPROVED', o.total_amount, 'Approved for courier pickup', DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY)
FROM shop_orders o JOIN seller_suborders s ON s.order_id = o.id
WHERE o.order_number = 'MV-SEED-0008' AND NOT EXISTS (SELECT 1 FROM return_requests WHERE order_number = 'MV-SEED-0008');

-- === SEED ONE EXTRA COUPON FOR CHECKOUT ===
INSERT INTO coupons (code, description, discount_type, discount_value, min_order_amount, max_discount_amount, usage_limit, used_count, active, created_at)
SELECT 'MIVORA10', 'Welcome 10% luxury offer on orders above ₹999', 'PERCENT', 10.00, 999.00, 750.00, 500, 4, b'1', NOW()
WHERE NOT EXISTS (SELECT 1 FROM coupons WHERE code = 'MIVORA10');
