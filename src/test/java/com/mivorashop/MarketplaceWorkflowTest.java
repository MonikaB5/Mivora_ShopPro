package com.mivorashop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import javax.imageio.ImageIO;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MarketplaceWorkflowTest {

    private static final Path UPLOAD_DIRECTORY = Path.of(
            System.getProperty("java.io.tmpdir"),
            "mivorashop-test-uploads-" + UUID.randomUUID());

    @DynamicPropertySource
    static void configureUploadDirectory(DynamicPropertyRegistry registry) {
        registry.add("app.upload-dir", () -> UPLOAD_DIRECTORY.toString());
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository users;

    @Autowired
    private ProductRepository products;

    @Autowired
    private CartRepository carts;

    @Autowired
    private OrderRepository orders;

    @Autowired
    private OrderItemRepository orderItems;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private AppUser customer;
    private AppUser seller;
    private AppUser admin;
    private Product product;

    @BeforeEach
    void setUp() {
        customer = saveUser("buyer@example.test", "CUSTOMER", "ACTIVE");
        seller = saveUser("seller@example.test", "SELLER", "APPROVED");
        admin = saveUser("admin@example.test", "ADMIN", "ACTIVE");

        product = new Product();
        product.name = "Test notebook";
        product.description = "A sample stationery item";
        product.price = new BigDecimal("100.00");
        product.stock = 5;
        product.sellerId = seller.id;
        product.status = "ACTIVE";
        product = products.save(product);
    }

    @Test
    void customerCanPurchaseAndSellerAndAdminSeeCommissionSafeData() throws Exception {
        MockHttpSession customerSession = sessionFor(customer);

        mvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Test notebook"))
                .andExpect(jsonPath("$[0].sellerName").value("Test User"));

        mvc.perform(get("/api/seller/products")
                        .session(customerSession))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/cart/items")
                        .session(customerSession)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new StoreController.CartRequest(product.id, 2))))
                .andExpect(status().isOk());

        MvcResult cartResult = mvc.perform(get("/api/cart").session(customerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lineTotal").value(200.0))
                .andReturn();
        long cartItemId = objectMapper.readTree(
                cartResult.getResponse().getContentAsString())
                .get(0).get("cartItemId").asLong();

        mvc.perform(put("/api/cart/items/" + cartItemId)
                        .session(customerSession)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new StoreController.CartRequest(product.id, 3))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(3))
                .andExpect(jsonPath("$.lineTotal").value(300.0));

        mvc.perform(post("/api/orders/checkout")
                        .session(customerSession)
                        .contentType("application/json")
                        .content("""
                                {
                                  "paymentMethod":"COD",
                                  "shippingName":"Test Recipient",
                                  "shippingPhone":"5550001",
                                  "shippingAddress":"10 Test Street"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(300.0))
                .andExpect(jsonPath("$.commissionAmount").value(15.0))
                .andExpect(jsonPath("$.paymentStatus").value("PENDING"));

        assertThat(products.findById(product.id).orElseThrow().stock).isEqualTo(2);
        assertThat(carts.findByCustomerId(customer.id)).isEmpty();

        mvc.perform(get("/api/seller/orders")
                        .session(sessionFor(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].customerName").value("Test User"))
                .andExpect(jsonPath("$[0].items[0].productName").value("Test notebook"))
                .andExpect(jsonPath("$[0].items[0].quantity").value(3))
                .andExpect(jsonPath("$[0].items[0].unitPrice").value(100.0))
                .andExpect(jsonPath("$[0].items[0].lineTotal").value(300.0))
                .andExpect(result -> assertThat(
                        result.getResponse().getContentAsString())
                        .doesNotContain(
                                "buyer@example.test", "5550001", "10 Test Street"));

        mvc.perform(get("/api/admin/dashboard").session(sessionFor(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productsSold").value(3))
                .andExpect(jsonPath("$.totalCommission").value(15.0))
                .andExpect(jsonPath("$.commissionRate").value(5));
    }

    @Test
    void customerCanRegisterAndAuthenticate() throws Exception {
        mvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content("""
                                {
                                  "fullName":"New Customer",
                                  "email":"new-customer@example.test",
                                  "deliveryAddress":"123 Test Street",
                                  "password":"test-password",
                                  "role":"CUSTOMER"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.deliveryAddress").value("123 Test Street"));

        AppUser registered = users.findByEmail("new-customer@example.test")
                .orElseThrow();
        assertThat(registered.deliveryAddress).isEqualTo("123 Test Street");
        assertThat(registered.passwordHash).isNotEqualTo("test-password");

        mvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("""
                                {
                                  "email":"new-customer@example.test",
                                  "password":"test-password"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("New Customer"))
                .andExpect(jsonPath("$.deliveryAddress").value("123 Test Street"));

        mvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("""
                                {
                                  "email":"new-customer@example.test",
                                  "password":"wrong-password"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message")
                        .value("Invalid credentials or account not approved"));
    }

    @Test
    void sellerMustApplyThroughSellerRegistrationAndWaitForApproval() throws Exception {
        String sellerRequest = """
                {
                  "fullName":"New Seller",
                  "email":"new-seller@example.test",
                  "phone":"5550002",
                  "password":"seller-password",
                  "role":"SELLER",
                  "shopName":"New Shop",
                  "shopAddress":"20 Seller Street",
                  "businessDetails":"Independent retail shop"
                }
                """;

        mvc.perform(post("/api/auth/register")
                        .contentType("application/json")
                        .content(sellerRequest))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("This registration form only creates customer accounts; use the seller application for seller accounts"));
        assertThat(users.existsByEmail("new-seller@example.test")).isFalse();

        MvcResult registration = mvc.perform(post("/api/auth/seller/register")
                        .contentType("application/json")
                        .content(sellerRequest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("SELLER"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();

        long sellerId = objectMapper.readTree(
                registration.getResponse().getContentAsString()).get("id").asLong();
        AppUser pendingSeller = users.findById(sellerId).orElseThrow();
        assertThat(pendingSeller.passwordHash).isNotEqualTo("seller-password");

        mvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("""
                                {
                                  "email":"new-seller@example.test",
                                  "password":"seller-password"
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message")
                        .value("Invalid credentials or account not approved"));

        mvc.perform(get("/api/seller/dashboard")
                        .session(sessionFor(pendingSeller)))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/admin/sellers/" + sellerId + "/status")
                        .session(sessionFor(admin))
                        .contentType("application/json")
                        .content("{\"status\":\"APPROVED\"}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/auth/login")
                        .contentType("application/json")
                        .content("""
                                {
                                  "email":"new-seller@example.test",
                                  "password":"seller-password"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SELLER"))
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void sellerCanManageOnlyOwnedProductsAndCannotUseCustomerCart() throws Exception {
        AppUser anotherSeller = saveUser(
                "another-owner@example.test", "SELLER", "APPROVED");
        Product anotherProduct = new Product();
        anotherProduct.name = "Other shop product";
        anotherProduct.price = new BigDecimal("25.00");
        anotherProduct.stock = 2;
        anotherProduct.sellerId = anotherSeller.id;
        anotherProduct.status = "ACTIVE";
        anotherProduct = products.save(anotherProduct);

        String productRequest = """
                {
                  "name":"Seller-owned product",
                  "description":"An item from this shop",
                  "price":49.50,
                  "stock":4,
                  "imageUrl":"/uploads/seller-product.png",
                  "brand":"Test Brand"
                }
                """;
        MvcResult created = mvc.perform(post("/api/seller/products")
                        .session(sessionFor(seller))
                        .contentType("application/json")
                        .content(productRequest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sellerId").value(seller.id))
                .andExpect(jsonPath("$.imageUrl").value("/uploads/seller-product.png"))
                .andReturn();
        long productId = objectMapper.readTree(
                created.getResponse().getContentAsString()).get("id").asLong();

        mvc.perform(get("/api/seller/products").session(sessionFor(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(productId))
                .andExpect(jsonPath("$[0].imageUrl").value("/uploads/seller-product.png"));

        mvc.perform(get("/api/seller/products/" + anotherProduct.id)
                        .session(sessionFor(seller)))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/seller/products/" + anotherProduct.id)
                        .session(sessionFor(seller))
                        .contentType("application/json")
                        .content(productRequest))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/cart/items")
                        .session(sessionFor(seller))
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new StoreController.CartRequest(productId, 1))))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/products/" + productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value("/uploads/seller-product.png"));
    }

    @Test
    void cancelledOrdersAreExcludedFromSellerSalesAndProductsSold() throws Exception {
        ShopOrder order = new ShopOrder();
        order.customerId = customer.id;
        order.totalAmount = new BigDecimal("100.00");
        order.status = "CANCELLED";
        order.orderNumber = "MV-CANCELLED-1";
        order = orders.save(order);

        OrderItem item = new OrderItem();
        item.orderId = order.id;
        item.productId = product.id;
        item.sellerId = seller.id;
        item.productName = product.name;
        item.unitPrice = product.price;
        item.quantity = 1;
        item.lineTotal = product.price;
        item.commissionAmount = new BigDecimal("5.00");
        orderItems.save(item);

        mvc.perform(get("/api/seller/dashboard").session(sessionFor(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productsSold").value(0))
                .andExpect(jsonPath("$.totalSales").value(0))
                .andExpect(jsonPath("$.commission").value(0));
        mvc.perform(get("/api/seller/reports/sales").session(sessionFor(seller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSales").value(0))
                .andExpect(jsonPath("$.commission").value(0))
                .andExpect(jsonPath("$.netEarnings").value(0));
    }

    @Test
    void approvedSellerCanUploadAndServeProductImage() throws Exception {
        ByteArrayOutputStream imageBytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "png", imageBytes);
        MockMultipartFile image = new MockMultipartFile(
                "file", "product.png", "image/png", imageBytes.toByteArray());

        MvcResult result = mvc.perform(
                        multipart("/api/seller/product-images")
                                .file(image)
                                .session(sessionFor(seller)))
                .andExpect(status().isOk())
                .andReturn();
        String imageUrl = objectMapper.readTree(
                result.getResponse().getContentAsString()).get("imageUrl").asText();
        Path storedImage = UPLOAD_DIRECTORY.resolve(
                imageUrl.substring(imageUrl.lastIndexOf('/') + 1));

        try {
            assertThat(Files.exists(storedImage)).isTrue();
            mvc.perform(get(imageUrl))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("image/png"));
        } finally {
            Files.deleteIfExists(storedImage);
            Files.deleteIfExists(UPLOAD_DIRECTORY);
        }
    }

    @Test
    void invalidCartRequestsReturnActionableMessages() throws Exception {
        MockHttpSession customerSession = sessionFor(customer);

        mvc.perform(post("/api/orders/checkout")
                        .session(customerSession)
                        .contentType("application/json")
                        .content("""
                                {
                                  "paymentMethod":"COD",
                                  "shippingName":"Test Recipient",
                                  "shippingPhone":"5550001",
                                  "shippingAddress":"10 Test Street"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Your cart is empty"));

        mvc.perform(post("/api/cart/items")
                        .session(customerSession)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new StoreController.CartRequest(product.id, 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("quantity: must be greater than or equal to 1"));
    }

    @Test
    void sellerAndAnonymousUsersCannotAccessAdminEndpoints() throws Exception {
        mvc.perform(get("/api/admin/dashboard").session(sessionFor(seller)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied"));

        mvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Please log in"));
    }

    @Test
    void sellerCanAdvanceItsOwnOrdersThroughFulfillmentStatuses() throws Exception {
        ShopOrder order = new ShopOrder();
        order.customerId = customer.id;
        order.totalAmount = new BigDecimal("100.00");
        order.status = "PLACED";
        order.orderNumber = "MV-SELLER-1";
        order = orders.save(order);

        OrderItem item = new OrderItem();
        item.orderId = order.id;
        item.productId = product.id;
        item.sellerId = seller.id;
        item.productName = product.name;
        item.unitPrice = product.price;
        item.quantity = 1;
        item.lineTotal = product.price;
        item.commissionAmount = new BigDecimal("5.00");
        orderItems.save(item);

        mvc.perform(put("/api/seller/orders/" + order.id + "/status")
                        .session(sessionFor(seller))
                        .contentType("application/json")
                        .content("{\"status\":\"PROCESSING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Order status updated"));
        assertThat(orders.findById(order.id).orElseThrow().status).isEqualTo("PROCESSING");

        mvc.perform(put("/api/seller/orders/" + order.id + "/status")
                        .session(sessionFor(seller))
                        .contentType("application/json")
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Order must advance to SHIPPED"));
        assertThat(orders.findById(order.id).orElseThrow().status).isEqualTo("PROCESSING");

        mvc.perform(put("/api/seller/orders/" + order.id + "/status")
                        .session(sessionFor(customer))
                        .contentType("application/json")
                        .content("{\"status\":\"SHIPPED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void sellerCannotUpdateMixedSellerOrders() throws Exception {
        AppUser anotherSeller = saveUser(
                "another-seller@example.test", "SELLER", "APPROVED");
        Product anotherProduct = new Product();
        anotherProduct.name = "Another seller product";
        anotherProduct.price = new BigDecimal("50.00");
        anotherProduct.stock = 2;
        anotherProduct.sellerId = anotherSeller.id;
        anotherProduct.status = "ACTIVE";
        anotherProduct = products.save(anotherProduct);

        ShopOrder order = new ShopOrder();
        order.customerId = customer.id;
        order.totalAmount = new BigDecimal("150.00");
        order.status = "PLACED";
        order.orderNumber = "MV-MIXED-SELLER-1";
        order = orders.save(order);

        OrderItem sellerItem = new OrderItem();
        sellerItem.orderId = order.id;
        sellerItem.productId = product.id;
        sellerItem.sellerId = seller.id;
        sellerItem.productName = product.name;
        sellerItem.unitPrice = product.price;
        sellerItem.quantity = 1;
        sellerItem.lineTotal = product.price;
        orderItems.save(sellerItem);

        OrderItem otherSellerItem = new OrderItem();
        otherSellerItem.orderId = order.id;
        otherSellerItem.productId = anotherProduct.id;
        otherSellerItem.sellerId = anotherSeller.id;
        otherSellerItem.productName = anotherProduct.name;
        otherSellerItem.unitPrice = anotherProduct.price;
        otherSellerItem.quantity = 1;
        otherSellerItem.lineTotal = anotherProduct.price;
        orderItems.save(otherSellerItem);

        mvc.perform(put("/api/seller/orders/" + order.id + "/status")
                        .session(sessionFor(seller))
                        .contentType("application/json")
                        .content("{\"status\":\"PROCESSING\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(
                        "You can only update orders containing products from your shop"));
        assertThat(orders.findById(order.id).orElseThrow().status).isEqualTo("PLACED");
    }

    @Test
    void customerCannotReadAnotherCustomersOrder() throws Exception {
        ShopOrder order = new ShopOrder();
        order.customerId = customer.id;
        order.totalAmount = new BigDecimal("100.00");
        order.status = "PLACED";
        order.orderNumber = "MV-TEST-1";
        order = orders.save(order);

        OrderItem item = new OrderItem();
        item.orderId = order.id;
        item.productId = product.id;
        item.sellerId = seller.id;
        item.productName = product.name;
        item.unitPrice = product.price;
        item.quantity = 1;
        item.lineTotal = product.price;
        orderItems.save(item);

        AppUser anotherCustomer = saveUser(
                "another@example.test", "CUSTOMER", "ACTIVE");
        mvc.perform(get("/api/orders/my-orders/" + order.id)
                        .session(sessionFor(anotherCustomer)))
                .andExpect(status().isForbidden());
    }

    private AppUser saveUser(String email, String role, String status) {
        AppUser user = new AppUser(
                "Test User", email, "5550001",
                passwordEncoder.encode("test-password"), role);
        user.status = status;
        if ("SELLER".equals(role)) user.shopName = "Test Shop";
        return users.save(user);
    }

    private MockHttpSession sessionFor(AppUser user) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("userId", user.id);
        return session;
    }
}
