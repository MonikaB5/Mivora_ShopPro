-- MivoraShop V4: Idempotent Seller Analytics, Orders, Reviews, Payouts & Returns Dataset
-- Preserves all existing records. Safe to re-run (uses unique SKU / order_number guards).
-- Never drops tables or deletes existing customer/seller/order data.

USE mivorashop;

-- 1. Add realistic products for existing sellers balu@gmail.com (id=7), janu@gmail.com (id=15), sakthi@gmail.com (id=16)
INSERT INTO products (seller_id, category_id, name, brand, sku, description, price, original_price, discount_percentage, stock, low_stock_threshold, color, size, material, fit, fabric, design, product_length, occasion, image_url, status, approval_status, featured, trending, rating_avg, review_count, sold_count, view_count, version, created_at)
SELECT 7, 11, 'Artisan Ceramic Coffee Mug Set', 'XYZ Crafts', 'XYZ-HOME-001', 'Hand-glazed matte emerald stoneware pour-over coffee carafe and mug set for calm mornings.', 1899.00, 2499.00, 24.01, 22, 5, 'Emerald Green, Cream', '600 ml', 'Stoneware Ceramic', NULL, NULL, 'Matte Glaze', NULL, 'Home & Gifting', '/images/products/ceramic-coffee-set.svg', 'ACTIVE', 'APPROVED', b'1', b'1', 4.70, 3, 14, 68, 0, DATE_SUB(NOW(), INTERVAL 28 DAY)
WHERE EXISTS (SELECT 1 FROM app_users WHERE id = 7) AND NOT EXISTS (SELECT 1 FROM products WHERE sku = 'XYZ-HOME-001');

INSERT INTO products (seller_id, category_id, name, brand, sku, description, price, original_price, discount_percentage, stock, low_stock_threshold, color, size, material, fit, fabric, design, product_length, occasion, image_url, status, approval_status, featured, trending, rating_avg, review_count, sold_count, view_count, version, created_at)
SELECT 7, 9, 'Executive Leather-Bound Notebook', 'XYZ Stationery', 'XYZ-STAT-002', 'Stitched emerald leather A5 journal with gilded ivory archival pages and gold ribbon marker.', 999.00, 1399.00, 28.59, 4, 5, 'Emerald Green, Tan', 'A5 (200 pages)', 'Leather & 120gsm Paper', NULL, NULL, 'Gilded Edge', NULL, 'Office', '/images/products/leather-journal.svg', 'ACTIVE', 'APPROVED', b'1', b'0', 4.50, 2, 19, 85, 0, DATE_SUB(NOW(), INTERVAL 24 DAY)
WHERE EXISTS (SELECT 1 FROM app_users WHERE id = 7) AND NOT EXISTS (SELECT 1 FROM products WHERE sku = 'XYZ-STAT-002');

INSERT INTO products (seller_id, category_id, name, brand, sku, description, price, original_price, discount_percentage, stock, low_stock_threshold, color, size, material, fit, fabric, design, product_length, occasion, image_url, status, approval_status, featured, trending, rating_avg, review_count, sold_count, view_count, version, created_at)
SELECT 7, 10, 'Raw Wildflower Estate Honey', 'XYZ Pantry', 'XYZ-GROC-003', 'Single-origin unfiltered forest honey in an heirloom glass jar for everyday wellness.', 599.00, 799.00, 25.03, 0, 5, 'Golden Amber', '500 g', 'Pure Honey', NULL, NULL, 'Artisan Jar', NULL, 'Wellness', '/images/products/organic-honey.svg', 'ACTIVE', 'APPROVED', b'0', b'1', 4.80, 2, 26, 92, 0, DATE_SUB(NOW(), INTERVAL 20 DAY)
WHERE EXISTS (SELECT 1 FROM app_users WHERE id = 7) AND NOT EXISTS (SELECT 1 FROM products WHERE sku = 'XYZ-GROC-003');

INSERT INTO products (seller_id, category_id, name, brand, sku, description, price, original_price, discount_percentage, stock, low_stock_threshold, color, size, material, fit, fabric, design, product_length, occasion, image_url, status, approval_status, featured, trending, rating_avg, review_count, sold_count, view_count, version, created_at)
SELECT 15, 5, 'Handwoven Emerald Silk Saree', 'Balu Looms', 'BALU-SAR-002', 'Classic woven silk saree with intricate gold zari border crafted for festive elegance.', 4899.00, 6299.00, 22.23, 14, 5, 'Emerald Gold, Maroon', 'Free Size', NULL, NULL, 'Pure Silk', 'Zari Border', '6.3m', 'Wedding & Festive', '/images/products/womens-designer-saree.jpg', 'ACTIVE', 'APPROVED', b'1', b'1', 4.90, 2, 11, 74, 0, DATE_SUB(NOW(), INTERVAL 25 DAY)
WHERE EXISTS (SELECT 1 FROM app_users WHERE id = 15) AND NOT EXISTS (SELECT 1 FROM products WHERE sku = 'BALU-SAR-002');

INSERT INTO products (seller_id, category_id, name, brand, sku, description, price, original_price, discount_percentage, stock, low_stock_threshold, color, size, material, fit, fabric, design, product_length, occasion, image_url, status, approval_status, featured, trending, rating_avg, review_count, sold_count, view_count, version, created_at)
SELECT 15, 12, 'Structured Tan Everyday Handbag', 'Balu Crafts', 'BALU-BAG-003', 'Minimalist pebble-textured tote handbag with brushed gold hardware and organizer pockets.', 2599.00, 3299.00, 21.22, 3, 5, 'Burgundy Tan, Ivory', 'Medium', 'Vegan Leather', NULL, NULL, 'Structured Tote', NULL, 'Work & Casual', '/images/products/womens-handbag.jpg', 'ACTIVE', 'APPROVED', b'0', b'1', 4.40, 1, 9, 55, 0, DATE_SUB(NOW(), INTERVAL 18 DAY)
WHERE EXISTS (SELECT 1 FROM app_users WHERE id = 15) AND NOT EXISTS (SELECT 1 FROM products WHERE sku = 'BALU-BAG-003');

INSERT INTO products (seller_id, category_id, name, brand, sku, description, price, original_price, discount_percentage, stock, low_stock_threshold, color, size, material, fit, fabric, design, product_length, occasion, image_url, status, approval_status, featured, trending, rating_avg, review_count, sold_count, view_count, version, created_at)
SELECT 16, 14, 'Botanical Glow Facial Serum', 'Sakthi Botanicals', 'SAK-CARE-001', 'Cold-pressed vitamin-C botanical serum in UV-safe amber glass dropper bottle.', 1199.00, 1599.00, 25.02, 28, 5, 'Amber Glass', '30 ml', 'Natural Elixir', NULL, NULL, 'Dropper Bottle', NULL, 'Daily Skincare', '/images/products/botanical-serum.svg', 'ACTIVE', 'APPROVED', b'1', b'1', 4.75, 2, 18, 94, 0, DATE_SUB(NOW(), INTERVAL 26 DAY)
WHERE EXISTS (SELECT 1 FROM app_users WHERE id = 16) AND NOT EXISTS (SELECT 1 FROM products WHERE sku = 'SAK-CARE-001');

INSERT INTO products (seller_id, category_id, name, brand, sku, description, price, original_price, discount_percentage, stock, low_stock_threshold, color, size, material, fit, fabric, design, product_length, occasion, image_url, status, approval_status, featured, trending, rating_avg, review_count, sold_count, view_count, version, created_at)
SELECT 16, 11, 'Handcrafted Ceramic Brew Set', 'Sakthi Home', 'SAK-HOME-002', 'Minimal stoneware coffee brewer with satin mineral glaze and gold accent handle.', 2099.00, 2799.00, 25.01, 16, 5, 'Emerald, Cream', '550 ml', 'Ceramic', NULL, NULL, 'Artisan Glaze', NULL, 'Home & Dining', '/images/products/ceramic-coffee-set.svg', 'ACTIVE', 'APPROVED', b'1', b'0', 4.60, 1, 12, 62, 0, DATE_SUB(NOW(), INTERVAL 21 DAY)
WHERE EXISTS (SELECT 1 FROM app_users WHERE id = 16) AND NOT EXISTS (SELECT 1 FROM products WHERE sku = 'SAK-HOME-002');

INSERT INTO products (seller_id, category_id, name, brand, sku, description, price, original_price, discount_percentage, stock, low_stock_threshold, color, size, material, fit, fabric, design, product_length, occasion, image_url, status, approval_status, featured, trending, rating_avg, review_count, sold_count, view_count, version, created_at)
SELECT 16, 10, 'Forest Wildflower Raw Honey', 'Sakthi Naturals', 'SAK-GROC-003', 'Pure raw forest wildflower honey sourced directly from hill apiaries.', 699.00, 899.00, 22.25, 4, 5, 'Golden', '500 g', 'Pure Honey', NULL, NULL, 'Glass Jar', NULL, 'Wellness', '/images/products/organic-honey.svg', 'ACTIVE', 'APPROVED', b'0', b'1', 4.85, 1, 21, 79, 0, DATE_SUB(NOW(), INTERVAL 15 DAY)
WHERE EXISTS (SELECT 1 FROM app_users WHERE id = 16) AND NOT EXISTS (SELECT 1 FROM products WHERE sku = 'SAK-GROC-003');
