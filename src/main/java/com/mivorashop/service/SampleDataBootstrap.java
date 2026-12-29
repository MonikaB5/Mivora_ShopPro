package com.mivorashop.service;

import com.mivorashop.*;
import com.mivorashop.entity.InventoryHistory;
import com.mivorashop.entity.ProductImage;
import com.mivorashop.entity.ProductPriceHistory;
import com.mivorashop.entity.ProductVariant;
import com.mivorashop.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Idempotent database seeder for 10 sample approved sellers and 10 sample products
 * with permanent local product images under /images/products/*.png.
 * Preserves all existing records and never creates duplicates across restarts.
 */
@Component
@Order(20)
public class SampleDataBootstrap implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SampleDataBootstrap.class);

    private final UserRepository users;
    private final SellerProfileRepository sellerProfiles;
    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductImageRepository productImages;
    private final ProductVariantRepository productVariants;
    private final InventoryHistoryRepository inventoryHistory;
    private final ProductPriceHistoryRepository priceHistory;
    private final PasswordEncoder encoder;
    private final boolean enabled;
    private final String defaultSellerPassword;

    public SampleDataBootstrap(
            UserRepository users,
            SellerProfileRepository sellerProfiles,
            CategoryRepository categories,
            ProductRepository products,
            ProductImageRepository productImages,
            ProductVariantRepository productVariants,
            InventoryHistoryRepository inventoryHistory,
            ProductPriceHistoryRepository priceHistory,
            PasswordEncoder encoder,
            @Value("${app.sample-data.enabled:true}") boolean enabled,
            @Value("${SAMPLE_SELLER_PASSWORD:MivoraSeller#2026}") String defaultSellerPassword) {
        this.users = users;
        this.sellerProfiles = sellerProfiles;
        this.categories = categories;
        this.products = products;
        this.productImages = productImages;
        this.productVariants = productVariants;
        this.inventoryHistory = inventoryHistory;
        this.priceHistory = priceHistory;
        this.encoder = encoder;
        this.enabled = enabled;
        this.defaultSellerPassword = defaultSellerPassword;
    }

    private record SeedSeller(
            String fullName, String email, String phone, String shopName,
            String businessName, String city, String state, String postalCode,
            String shopAddress, String details) {}

    private record SeedProduct(
            String sku, String sellerEmail, String categoryName, String name, String brand,
            String description, String price, String originalPrice, String discount,
            int stock, String colors, String sizes, String material, String fit,
            String fabric, String design, String productLength, String occasion,
            String imageUrl, boolean featured, boolean trending) {}

    @Override
    @Transactional
    public void run(String... args) {
        if (!enabled) {
            log.info("Sample data seeding skipped (app.sample-data.enabled=false).");
            return;
        }

        List<SeedSeller> sellers = List.of(
                new SeedSeller("Suresh Kumar", "sk.enterprises@mivorashop.demo", "9840011001",
                        "SK Enterprises", "SK Enterprises Pvt Ltd", "Chennai", "Tamil Nadu", "600001",
                        "14 Anna Salai, George Town, Chennai", "Premium executive stationery and corporate gifting supplier."),
                new SeedSeller("Rajesh Sharma", "royal.fashion@mivorashop.demo", "9820011002",
                        "Royal Fashion House", "Royal Fashion House LLP", "Mumbai", "Maharashtra", "400001",
                        "22 Kala Ghoda, Fort, Mumbai", "Tailored formal menswear and contemporary shirting."),
                new SeedSeller("Arjun Nair", "urban.footwear@mivorashop.demo", "9845011003",
                        "Urban Footwear", "Urban Footwear India", "Bengaluru", "Karnataka", "560001",
                        "8 Church Street, Indiranagar, Bengaluru", "Hand-finished casual leather sneakers and everyday footwear."),
                new SeedSeller("Meera Joshi", "classic.accessories@mivorashop.demo", "9811011004",
                        "Classic Accessories", "Classic Accessories Studio", "New Delhi", "Delhi", "110001",
                        "45 Khan Market, New Delhi", "Luxury leather handbags, totes, and travel accessories."),
                new SeedSeller("Kavita Reddy", "trendy.collections@mivorashop.demo", "9849011005",
                        "Trendy Collections", "Trendy Collections Boutique", "Hyderabad", "Telangana", "500001",
                        "19 Jubilee Hills Road, Hyderabad", "Contemporary ethnic kurtis and artisanal festive wear."),
                new SeedSeller("Vikram Malhotra", "elite.lifestyle@mivorashop.demo", "9831011006",
                        "Elite Lifestyle", "Elite Lifestyle Audio & Tech", "Pune", "Maharashtra", "411001",
                        "101 Koregaon Park, Pune", "Acoustic audio gear, headphones, and minimalist lifestyle tech."),
                new SeedSeller("Lakshmi Iyer", "grace.saree@mivorashop.demo", "9443011007",
                        "Grace Saree Center", "Grace Saree Heritage Looms", "Kanchipuram", "Tamil Nadu", "631501",
                        "7 Gandhi Road, Kanchipuram", "Authentic Kanjeevaram silk and designer woven sarees."),
                new SeedSeller("Deepak Verma", "prime.retail@mivorashop.demo", "9876011008",
                        "Prime Retail Solutions", "Prime Retail Leather Goods", "Jaipur", "Rajasthan", "302001",
                        "56 MI Road, Jaipur", "Full-grain handcrafted office briefcases and business leather."),
                new SeedSeller("Ananya Sen", "modern.style@mivorashop.demo", "9830011009",
                        "Modern Style Hub", "Modern Style Horology", "Kolkata", "West Bengal", "700016",
                        "31 Park Street, Kolkata", "Classic analog wrist watches and dress timepieces."),
                new SeedSeller("Rohan Kapoor", "fashion.avenue@mivorashop.demo", "9810011010",
                        "Fashion Avenue", "Fashion Avenue Athletics", "Ahmedabad", "Gujarat", "380009",
                        "18 CG Road, Navrangpura, Ahmedabad", "Performance athletic shoes and running footwear."),
                new SeedSeller("Karthik Subramanian", "aurora.stationery@mivorashop.demo", "9840011011",
                        "Aurora Stationery Co", "Aurora Paper & Pens", "Coimbatore", "Tamil Nadu", "641001",
                        "12 Race Course Road, Coimbatore", "Archival journals, planners, and luxury desk instruments."),
                new SeedSeller("Neha Kulkarni", "velvet.drape@mivorashop.demo", "9822011012",
                        "Velvet Drape Looms", "Velvet Drape Textiles", "Surat", "Gujarat", "395003",
                        "77 Ring Road Textile Market, Surat", "Designer Banarasi, organza, and festive silk drapes."),
                new SeedSeller("Siddharth Rao", "apex.electronics@mivorashop.demo", "9845011013",
                        "Apex Electronics", "Apex Audio & Gadgets", "Bengaluru", "Karnataka", "560038",
                        "34 100 Feet Road, Indiranagar, Bengaluru", "Wireless audio, smart accessories, and studio gear."),
                new SeedSeller("Divya Menon", "kerala.botanicals@mivorashop.demo", "9447011014",
                        "Kerala Botanicals", "Kerala Pure Ayurveda", "Kochi", "Kerala", "682016",
                        "9 Panampilly Nagar, Kochi", "Cold-pressed botanical serums and natural skincare."),
                new SeedSeller("Ramesh Gupta", "deccan.pantry@mivorashop.demo", "9849011015",
                        "Deccan Pantry", "Deccan Organic Foods", "Hyderabad", "Telangana", "500034",
                        "51 Banjara Hills, Hyderabad", "Raw wildflower honey, artisanal teas, and estate spices."),
                new SeedSeller("Pooja Agarwal", "hearth.ceramic@mivorashop.demo", "9829011016",
                        "Hearth & Ceramic", "Hearth Studio Homeware", "Jaipur", "Rajasthan", "302004",
                        "16 Civil Lines, Jaipur", "Hand-thrown stoneware pour-overs, mugs, and dining sets."),
                new SeedSeller("Manoj Deshmukh", "heritage.leather@mivorashop.demo", "9823011017",
                        "Heritage Leatherworks", "Heritage Saddlery Pune", "Pune", "Maharashtra", "411004",
                        "28 FC Road, Pune", "Vegetable-tanned wallets, belts, and executive briefcases."),
                new SeedSeller("Shruti Patel", "lumina.wear@mivorashop.demo", "9825011018",
                        "Lumina Ethnic Wear", "Lumina Boutique Studio", "Vadodara", "Gujarat", "390007",
                        "42 Alkapuri Main Road, Vadodara", "Contemporary chikankari kurtis and Indo-western outfits."),
                new SeedSeller("Vivek Pillai", "crest.footwear@mivorashop.demo", "9444011019",
                        "Crest Footwear Studio", "Crest Bespoke Shoes", "Madurai", "Tamil Nadu", "625001",
                        "11 West Masi Street, Madurai", "Classic loafers, derby shoes, and cushioned sneakers."),
                new SeedSeller("Aishwarya Bhat", "solstice.watches@mivorashop.demo", "9845011020",
                        "Solstice Timepieces", "Solstice Horology Ltd", "Mysuru", "Karnataka", "570001",
                        "88 Sayyaji Rao Road, Mysuru", "Minimalist analog quartz and dress watches."),
                new SeedSeller("Gaurav Khanna", "northstar.mens@mivorashop.demo", "9811011021",
                        "Northstar Menswear", "Northstar Tailoring House", "Noida", "Uttar Pradesh", "201301",
                        "15 Sector 18 Market, Noida", "Formal cotton shirts, linen blazers, and smart trousers."),
                new SeedSeller("Priyanka Das", "bengal.weaves@mivorashop.demo", "9830011022",
                        "Bengal Handlooms", "Bengal Artisan Guild", "Kolkata", "West Bengal", "700029",
                        "63 Gariahat Road, Kolkata", "Handloom tant, tussar silk, and Jamdani sarees."),
                new SeedSeller("Nikhil Chawla", "zenith.gear@mivorashop.demo", "9818011023",
                        "Zenith Lifestyle Gear", "Zenith Tech Retail", "Gurugram", "Haryana", "122002",
                        "104 Cyber Hub Plaza, Gurugram", "Noise-cancelling audio and travel tech organizers."),
                new SeedSeller("Rekha Iyer", "veda.wellness@mivorashop.demo", "9443011024",
                        "Veda Pure Wellness", "Veda Herbals India", "Trichy", "Tamil Nadu", "620001",
                        "7 Thillai Nagar, Trichy", "Clean skincare elixirs, facial oils, and herbal soaps."),
                new SeedSeller("Harish Shetty", "malnad.grocers@mivorashop.demo", "9844011025",
                        "Malnad Fine Grocers", "Malnad Estate Direct", "Mangaluru", "Karnataka", "575001",
                        "24 Balmatta Road, Mangaluru", "Single-origin honey, coffee beans, and spice jars."),
                new SeedSeller("Tanvi Shah", "opal.handbags@mivorashop.demo", "9820011026",
                        "Opal Bags & Totes", "Opal Atelier Mumbai", "Mumbai", "Maharashtra", "400050",
                        "39 Linking Road, Bandra West, Mumbai", "Everyday luxury handbags, slings, and structured totes."),
                new SeedSeller("Prakash Tiwari", "kashi.silks@mivorashop.demo", "9415011027",
                        "Kashi Silk Emporium", "Kashi Looms Varanasi", "Varanasi", "Uttar Pradesh", "221001",
                        "18 Godowlia Chowk, Varanasi", "Traditional Banarasi brocade and bridal sarees."),
                new SeedSeller("Anjali Nair", "artisan.table@mivorashop.demo", "9446011028",
                        "Artisan Tableware", "Artisan Home Collective", "Thiruvananthapuram", "Kerala", "695003",
                        "55 Kowdiar Avenue, Thiruvananthapuram", "Ceramic coffee brewers, stoneware plates, and home accents."),
                new SeedSeller("Kunal Mehta", "stride.pro@mivorashop.demo", "9898011029",
                        "Stride Pro Sports", "Stride Performance Gear", "Ahmedabad", "Gujarat", "380015",
                        "91 Satellite Road, Ahmedabad", "Breathable knit marathon runners and cross-trainers."),
                new SeedSeller("Ritika Verma", "signature.gifts@mivorashop.demo", "9810011030",
                        "Signature Gift House", "Signature Curations LLP", "Chandigarh", "Chandigarh", "160017",
                        "40 Sector 17 Plaza, Chandigarh", "Executive pens, monogrammed journals, and curated hampers.")
        );

        int seededSellers = 0;
        for (SeedSeller s : sellers) {
            AppUser user = users.findByEmail(s.email()).orElse(null);
            if (user == null) {
                user = new AppUser(s.fullName(), s.email(), s.phone(), encoder.encode(defaultSellerPassword), "SELLER");
                user.status = "APPROVED";
                user.shopName = s.shopName();
                user.businessName = s.businessName();
                user.shopAddress = s.shopAddress();
                user.businessDetails = s.details();
                user.city = s.city();
                user.state = s.state();
                user.postalCode = s.postalCode();
                user.country = "India";
                user.emailVerified = true;
                user = users.save(user);
                seededSellers++;
            }
            if (sellerProfiles.findByUserId(user.id).isEmpty()) {
                SellerProfile sp = new SellerProfile();
                sp.userId = user.id;
                sp.mobileNumber = s.phone();
                sp.shopName = s.shopName();
                sp.businessName = s.businessName();
                sp.shopAddress = s.shopAddress();
                sp.businessDetails = s.details();
                sp.city = s.city();
                sp.state = s.state();
                sp.postalCode = s.postalCode();
                sp.country = "India";
                sp.approvalStatus = "APPROVED";
                sp.ratingAvg = new BigDecimal("4.70");
                sp.totalRatings = 12;
                sp.performanceScore = new BigDecimal("96.00");
                sp.updatedAt = LocalDateTime.now();
                sellerProfiles.save(sp);
            }
        }

        List<SeedProduct> sampleProducts = List.of(
                new SeedProduct("MV-SAMPLE-001", "sk.enterprises@mivorashop.demo", "Stationery",
                        "Premium Ballpoint Pen", "SK Executive",
                        "Weighted lacquered brass barrel in deep emerald green with champagne gold trim, smooth German ink refill, and presentation gift box.",
                        "899.00", "1299.00", "30.79", 60,
                        "Emerald Green, Matte Black, Royal Blue", "Standard",
                        "Brass & Gold Trim", null, null, "Engraved Cap", null, "Office & Gifting",
                        "/images/products/premium-ballpoint-pen.jpg", true, false),

                new SeedProduct("MV-SAMPLE-002", "urban.footwear@mivorashop.demo", "Shoes",
                        "Men's Casual Sneakers", "UrbanStride",
                        "Minimal low-top casual sneakers crafted with breathable full-grain leather upper, cushioned memory foam insole, and anti-slip rubber cupsole.",
                        "2499.00", "3299.00", "24.25", 35,
                        "Ivory White, Forest Green, Tan", "7, 8, 9, 10, 11",
                        "Full-Grain Leather", null, null, "Minimal Low-Top", null, "Casual Everyday",
                        "/images/products/mens-casual-sneakers.jpg", true, true),

                new SeedProduct("MV-SAMPLE-003", "grace.saree@mivorashop.demo", "Sarees",
                        "Women's Designer Saree", "Grace Looms",
                        "Handwoven Kanjeevaram silk designer saree in signature emerald green with intricate champagne gold zari temple border and matching unstitched blouse piece.",
                        "5499.00", "7499.00", "26.67", 20,
                        "Emerald Green, Maroon Gold, Ivory Gold", "Free Size",
                        null, null, "Pure Kanjeevaram Silk", "Zari Temple Border", "6.3m (incl. 0.8m blouse)", "Wedding & Festive",
                        "/images/products/womens-designer-saree.jpg", true, true),

                new SeedProduct("MV-SAMPLE-004", "prime.retail@mivorashop.demo", "Accessories",
                        "Leather Office Bag", "PrimeCraft",
                        "Structured cognac brown full-grain leather laptop messenger briefcase with solid brass buckles, padded 15.6-inch sleeve, and detachable shoulder strap.",
                        "3999.00", "5299.00", "24.53", 25,
                        "Cognac Brown, Espresso, Charcoal Black", "15.6 Inch",
                        "Full-Grain Leather", null, null, "Heritage Messenger", null, "Business & Travel",
                        "/images/products/leather-office-bag.jpg", true, false),

                new SeedProduct("MV-SAMPLE-005", "classic.accessories@mivorashop.demo", "Accessories",
                        "Women's Handbag", "Classic Tote",
                        "Refined structured everyday tote handbag crafted in pebble-textured vegan leather with brushed gold hardware, zip organizer pockets, and reinforced handles.",
                        "2799.00", "3599.00", "22.23", 30,
                        "Burgundy Tan, Ivory Cream, Emerald", "Medium",
                        "Pebble Leather", null, null, "Structured Tote", null, "Work & Brunch",
                        "/images/products/womens-handbag.jpg", false, true),

                new SeedProduct("MV-SAMPLE-006", "royal.fashion@mivorashop.demo", "Clothing",
                        "Men's Formal Shirt", "Royal Tailors",
                        "Tailored 100% Egyptian two-ply cotton formal dress shirt with mother-of-pearl buttons, crisp spread collar, and breathable all-day weave.",
                        "1699.00", "2199.00", "22.74", 45,
                        "Ivory White, Sky Blue, Sage Green", "S, M, L, XL, XXL",
                        "100% Egyptian Cotton", "Slim Fit", null, "Solid Twill", null, "Formal & Boardroom",
                        "/images/products/mens-formal-shirt.jpg", false, false),

                new SeedProduct("MV-SAMPLE-007", "modern.style@mivorashop.demo", "Accessories",
                        "Analog Wrist Watch", "Modern Chrono",
                        "Timeless dress watch featuring a sunburst emerald dial, brushed champagne gold stainless steel bezel, sapphire-coated glass, and stitched leather strap.",
                        "4299.00", "5999.00", "28.34", 18,
                        "Emerald/Brown, Gold/Black, Silver/Navy", "40mm Dial",
                        "Stainless Steel & Leather", null, null, "Sunburst Classic", null, "Evening & Formal",
                        "/images/products/analog-wrist-watch.jpg", true, true),

                new SeedProduct("MV-SAMPLE-008", "elite.lifestyle@mivorashop.demo", "Electronics",
                        "Wireless Headphones", "Elite Audio",
                        "Over-ear Bluetooth 5.3 headphones with active noise cancellation, plush memory-foam ear cushions, matte black & champagne gold finish, and 40-hour battery.",
                        "4999.00", "6999.00", "28.58", 22,
                        "Matte Black/Gold, Warm Ivory", "Standard Over-Ear",
                        "Anodized Aluminum & Leatherette", null, null, "Studio ANC", null, "Work & Travel",
                        "/images/products/wireless-headphones.jpg", true, true),

                new SeedProduct("MV-SAMPLE-009", "trendy.collections@mivorashop.demo", "Clothing",
                        "Traditional Kurti", "Trendy Loom",
                        "Straight-cut teal-emerald cotton-silk kurti accented with delicate gold zari thread embroidery along the neckline and sleeves for effortless festive elegance.",
                        "1499.00", "1999.00", "25.01", 40,
                        "Teal Emerald, Mustard Gold, Rose Ivory", "XS, S, M, L, XL",
                        "Cotton-Silk Blend", "Regular Fit", "Cotton-Silk", "Gold Zari Embroidery", "Knee Length", "Festive & Casual",
                        "/images/products/traditional-kurti.jpg", false, true),

                new SeedProduct("MV-SAMPLE-010", "fashion.avenue@mivorashop.demo", "Shoes",
                        "Sports Shoes", "AvenueRun",
                        "Lightweight engineered mesh running shoes with responsive dual-density cushioned sole, breathable knit collar, and high-traction rubber outsole.",
                        "2899.00", "3799.00", "23.69", 32,
                        "Charcoal/Emerald, Midnight Black, Slate White", "7, 8, 9, 10, 11",
                        "Engineered Knit Mesh", null, null, "Performance Runner", null, "Running & Gym",
                        "/images/products/sports-shoes.jpg", true, false),

                new SeedProduct("MV-SAMPLE-011", "aurora.stationery@mivorashop.demo", "Stationery",
                        "Leather-Bound Executive Journal", "Aurora Notes",
                        "Hand-stitched emerald leather hardcover A5 notebook with 200 gilded ivory archival pages and champagne gold ribbon marker.",
                        "1199.00", "1599.00", "25.02", 50,
                        "Emerald Green, Espresso Brown", "A5 (200 pages)",
                        "Leather & 120gsm Paper", null, null, "Gilded Hardcover", null, "Office & Journaling",
                        "/images/products/leather-journal.svg", true, false),

                new SeedProduct("MV-SAMPLE-012", "velvet.drape@mivorashop.demo", "Sarees",
                        "Banarasi Organza Silk Saree", "Velvet Drape",
                        "Featherlight woven organza saree finished with delicate floral gold motifs and rich brocade border for receptions and festivities.",
                        "4699.00", "6499.00", "27.70", 16,
                        "Champagne Ivory, Emerald Gold", "Free Size",
                        null, null, "Banarasi Organza", "Floral Zari", "6.3m with blouse", "Wedding & Reception",
                        "/images/products/womens-designer-saree.jpg", true, true),

                new SeedProduct("MV-SAMPLE-013", "apex.electronics@mivorashop.demo", "Electronics",
                        "Studio ANC Wireless Headphones", "ApexSound",
                        "Balanced spatial audio over-ear wireless headphones with hybrid active noise cancellation and multipoint Bluetooth pairing.",
                        "5499.00", "7499.00", "26.67", 20,
                        "Matte Black/Gold, Slate", "Over-Ear",
                        "Aluminum & Soft Leatherette", null, null, "Studio Wireless", null, "Studio & Travel",
                        "/images/products/wireless-headphones.jpg", false, true),

                new SeedProduct("MV-SAMPLE-014", "kerala.botanicals@mivorashop.demo", "Personal Care",
                        "Botanical Vitamin-C Glow Serum", "Kerala Pure",
                        "Cold-pressed plant botanical facial elixir in UV-protective amber glass dropper bottle for bright, hydrated daily skincare.",
                        "1299.00", "1799.00", "27.79", 45,
                        "Amber Botanical", "30 ml",
                        "Glass Dropper", null, null, "Natural Elixir", null, "Daily Skincare",
                        "/images/products/botanical-serum.svg", true, true),

                new SeedProduct("MV-SAMPLE-015", "deccan.pantry@mivorashop.demo", "Grocery",
                        "Raw Organic Wildflower Honey", "Deccan Estate",
                        "Unfiltered single-origin wildflower honey harvested ethically from forest apiaries, packed in a reusable glass jar.",
                        "649.00", "899.00", "27.81", 80,
                        "Golden Amber", "500 g",
                        "Pure Raw Honey", null, null, "Forest Harvest", null, "Pantry & Wellness",
                        "/images/products/organic-honey.svg", false, false),

                new SeedProduct("MV-SAMPLE-016", "hearth.ceramic@mivorashop.demo", "Home & Kitchen",
                        "Ceramic Pour-Over Coffee Carafe", "Hearth Studio",
                        "Hand-glazed matte emerald stoneware pour-over coffee maker with champagne gold handle and heat-retaining base.",
                        "2199.00", "2999.00", "26.68", 24,
                        "Matte Emerald, Warm Cream", "600 ml",
                        "Stoneware Ceramic", null, null, "Hand-Glazed", null, "Kitchen & Dining",
                        "/images/products/ceramic-coffee-set.svg", true, true),

                new SeedProduct("MV-SAMPLE-017", "heritage.leather@mivorashop.demo", "Accessories",
                        "Heritage Laptop Briefcase", "Heritage Craft",
                        "Full-grain vegetable-tanned commuter briefcase with antique brass fittings and reinforced luggage trolley sleeve.",
                        "4599.00", "5999.00", "23.34", 15,
                        "Dark Cognac, Tan", "16 Inch",
                        "Full-Grain Leather", null, null, "Executive Brief", null, "Corporate Travel",
                        "/images/products/leather-office-bag.jpg", false, false),

                new SeedProduct("MV-SAMPLE-018", "lumina.wear@mivorashop.demo", "Clothing",
                        "Embroidered Silk-Blend Kurti", "Lumina Studio",
                        "Graceful festive straight kurti adorned with subtle artisanal gold threadwork and breathable inner lining.",
                        "1799.00", "2499.00", "28.01", 34,
                        "Deep Teal, Ivory Gold", "XS, S, M, L, XL",
                        "Silk Blend", "Regular Fit", "Silk Blend", "Hand Embroidery", "Calf Length", "Festive",
                        "/images/products/traditional-kurti.jpg", false, true),

                new SeedProduct("MV-SAMPLE-019", "crest.footwear@mivorashop.demo", "Shoes",
                        "Minimalist Court Leather Sneakers", "Crest Studio",
                        "All-day cushioned low-top sneakers with soft leather lining and tonal forest-green heel accent.",
                        "2799.00", "3599.00", "22.23", 28,
                        "White/Emerald, Ivory/Tan", "7, 8, 9, 10, 11",
                        "Smooth Leather", null, null, "Court Classic", null, "Weekend Casual",
                        "/images/products/mens-casual-sneakers.jpg", false, false),

                new SeedProduct("MV-SAMPLE-020", "solstice.watches@mivorashop.demo", "Accessories",
                        "Solstice Emerald Dial Dress Watch", "Solstice Time",
                        "Slim 9mm case dress watch with sunburst emerald dial, gold indices, and genuine calfskin leather strap.",
                        "4799.00", "6499.00", "26.16", 14,
                        "Emerald/Gold, Black/Gold", "40mm",
                        "Steel & Leather", null, null, "Minimal Dress", null, "Formal",
                        "/images/products/analog-wrist-watch.jpg", true, false),

                new SeedProduct("MV-SAMPLE-021", "northstar.mens@mivorashop.demo", "Clothing",
                        "Crisp Linen-Cotton Dress Shirt", "Northstar",
                        "Breathable woven formal shirt tailored for sharp structure from morning meetings to evening dinners.",
                        "1899.00", "2499.00", "24.01", 38,
                        "Ivory White, Powder Blue", "S, M, L, XL, XXL",
                        "Linen-Cotton", "Tailored Fit", null, "Weave Solid", null, "Business",
                        "/images/products/mens-formal-shirt.jpg", false, false),

                new SeedProduct("MV-SAMPLE-022", "bengal.weaves@mivorashop.demo", "Sarees",
                        "Handloom Tussar Zari Saree", "Bengal Guild",
                        "Authentic Bengal handloom tussar saree woven by artisan families with understated champagne gold borders.",
                        "5199.00", "6999.00", "25.72", 12,
                        "Emerald Gold, Natural Ivory", "Free Size",
                        null, null, "Tussar Silk", "Handloom Border", "6.3m", "Cultural & Festive",
                        "/images/products/womens-designer-saree.jpg", false, false),

                new SeedProduct("MV-SAMPLE-023", "zenith.gear@mivorashop.demo", "Electronics",
                        "Zenith Acoustic Pro Headphones", "Zenith Gear",
                        "Low-latency wireless over-ear headphones built for crystal-clear calls and 45-hour extended battery life.",
                        "5299.00", "6999.00", "24.29", 19,
                        "Obsidian Gold, Pearl", "Standard",
                        "Metal & Memory Foam", null, null, "Pro Acoustic", null, "Commute & Office",
                        "/images/products/wireless-headphones.jpg", false, true),

                new SeedProduct("MV-SAMPLE-024", "veda.wellness@mivorashop.demo", "Personal Care",
                        "Ayurvedic Saffron Night Elixir", "Veda Herbals",
                        "Nourishing botanical oil serum formulated with Kashmiri saffron strands and sweet almond oil.",
                        "1499.00", "1999.00", "25.01", 40,
                        "Amber Glass", "30 ml",
                        "Botanical Oil", null, null, "Overnight Care", null, "Night Routine",
                        "/images/products/botanical-serum.svg", false, false),

                new SeedProduct("MV-SAMPLE-025", "malnad.grocers@mivorashop.demo", "Grocery",
                        "Malnad Forest Spice Honey", "Malnad Direct",
                        "Small-batch infused raw forest honey paired with hand-harvested cardamom and highland notes.",
                        "749.00", "999.00", "25.03", 65,
                        "Deep Amber", "500 g",
                        "Infused Honey", null, null, "Artisan Reserve", null, "Gifting & Pantry",
                        "/images/products/organic-honey.svg", false, true),

                new SeedProduct("MV-SAMPLE-026", "opal.handbags@mivorashop.demo", "Accessories",
                        "Structured Workday Leather Tote", "Opal Atelier",
                        "Roomy structured handbag designed to hold tablets, notebooks, and daily essentials effortlessly.",
                        "3199.00", "4199.00", "23.82", 22,
                        "Burgundy, Emerald, Sand", "Large",
                        "Pebble Leather", null, null, "Everyday Tote", null, "Work & Travel",
                        "/images/products/womens-handbag.jpg", false, false),

                new SeedProduct("MV-SAMPLE-027", "kashi.silks@mivorashop.demo", "Sarees",
                        "Royal Bridal Katan Silk Saree", "Kashi Looms",
                        "Opulent handwoven Varanasi Katan silk saree enriched with heirloom gold zari pallu detailing.",
                        "6899.00", "8999.00", "23.34", 10,
                        "Emerald Green, Bridal Gold", "Free Size",
                        null, null, "Katan Silk", "Heirloom Zari", "6.3m with blouse", "Bridal & Wedding",
                        "/images/products/womens-designer-saree.jpg", true, false),

                new SeedProduct("MV-SAMPLE-028", "artisan.table@mivorashop.demo", "Home & Kitchen",
                        "Emerald Matte Espresso Brewer", "Artisan Table",
                        "Modern sculptural ceramic coffee pot with drip-free spout and artisanal satin mineral finish.",
                        "2399.00", "3199.00", "25.01", 20,
                        "Forest Emerald, Cream", "500 ml",
                        "Ceramic", null, null, "Sculptural Brew", null, "Morning Coffee",
                        "/images/products/ceramic-coffee-set.svg", false, false),

                new SeedProduct("MV-SAMPLE-029", "stride.pro@mivorashop.demo", "Shoes",
                        "Marathon Knit Running Trainers", "Stride Pro",
                        "Featherweight responsive foam runners engineered for long-distance comfort and street traction.",
                        "3299.00", "4299.00", "23.26", 26,
                        "Charcoal/Emerald, Graphite", "7, 8, 9, 10, 11",
                        "Engineered Mesh", null, null, "Pro Marathon", null, "Running",
                        "/images/products/sports-shoes.jpg", false, true),

                new SeedProduct("MV-SAMPLE-030", "signature.gifts@mivorashop.demo", "Other",
                        "Executive Gift Pen & Journal Box", "Signature Gifts",
                        "Curated luxury desk gift combo featuring a weighted emerald pen and matching leather-bound notebook.",
                        "1999.00", "2799.00", "28.58", 30,
                        "Emerald & Gold", "Gift Box",
                        "Brass & Leather", null, null, "Gift Hamper", null, "Corporate Gifting",
                        "/images/products/leather-journal.svg", true, false),

                new SeedProduct("MV-SAMPLE-031", "sk.enterprises@mivorashop.demo", "Stationery",
                        "Champagne Gold Fountain Pen", "SK Executive",
                        "Smooth fine-nib fountain pen crafted in brushed champagne brass with converter and velvet pouch.",
                        "1499.00", "1999.00", "25.01", 25,
                        "Champagne Gold, Emerald", "Fine Nib",
                        "Brushed Brass", null, null, "Classic Fountain", null, "Executive Gifting",
                        "/images/products/premium-ballpoint-pen.jpg", false, false),

                new SeedProduct("MV-SAMPLE-032", "royal.fashion@mivorashop.demo", "Clothing",
                        "Tailored Twill Formal Shirt", "Royal Tailors",
                        "Wrinkle-resistant cotton twill dress shirt finished with gusseted hem and clean mitered cuffs.",
                        "1799.00", "2399.00", "25.01", 32,
                        "Crisp White, Ivory", "M, L, XL, XXL",
                        "100% Cotton Twill", "Slim Fit", null, "Smooth Twill", null, "Office Formal",
                        "/images/products/mens-formal-shirt.jpg", false, false),

                new SeedProduct("MV-SAMPLE-033", "urban.footwear@mivorashop.demo", "Shoes",
                        "Suede Trim Everyday Sneakers", "UrbanStride",
                        "Clean white court sneakers accented with warm tan suede trim and flexible stitched rubber sole.",
                        "2699.00", "3499.00", "22.86", 29,
                        "White/Tan, White/Green", "7, 8, 9, 10",
                        "Leather & Suede", null, null, "Low-Top Court", null, "Everyday",
                        "/images/products/mens-casual-sneakers.jpg", false, false),

                new SeedProduct("MV-SAMPLE-034", "classic.accessories@mivorashop.demo", "Accessories",
                        "Gold Hardware Satchel Bag", "Classic Tote",
                        "Compact structured satchel handbag with magnetic flap clasp and adjustable crossbody strap.",
                        "2499.00", "3299.00", "24.25", 24,
                        "Burgundy, Caramel", "Small-Medium",
                        "Textured Leather", null, null, "Satchel", null, "Evening & Day",
                        "/images/products/womens-handbag.jpg", false, false),

                new SeedProduct("MV-SAMPLE-035", "prime.retail@mivorashop.demo", "Other",
                        "Artisan Leather Desk Caddy Set", "PrimeCraft",
                        "Hand-stitched full-grain leather organizer satchel ideal for cables, pens, chargers, and travel documents.",
                        "2199.00", "2899.00", "24.15", 20,
                        "Cognac Brown", "Standard",
                        "Full-Grain Leather", null, null, "Travel Organizer", null, "Travel & Desk",
                        "/images/products/leather-office-bag.jpg", false, false),

                new SeedProduct("MV-SAMPLE-036", "trendy.collections@mivorashop.demo", "Clothing",
                        "Festive Zari Border Kurti", "Trendy Loom",
                        "Effortless everyday-to-festive straight kurti with fine woven zari sleeves and soft breathable finish.",
                        "1399.00", "1899.00", "26.33", 42,
                        "Emerald Teal, Warm Ivory", "XS, S, M, L, XL",
                        "Cotton-Silk", "Regular Fit", "Cotton-Silk", "Zari Border", "Knee Length", "Festive",
                        "/images/products/traditional-kurti.jpg", false, false)
        );

        int seededProducts = 0;
        for (SeedProduct sp : sampleProducts) {
            if (products.findBySku(sp.sku()).isPresent()) continue;
            AppUser seller = users.findByEmail(sp.sellerEmail()).orElse(null);
            if (seller == null) continue;
            Long categoryId = categories.findByNameIgnoreCase(sp.categoryName())
                    .map(c -> c.id).orElse(null);

            Product p = new Product();
            p.sku = sp.sku();
            p.sellerId = seller.id;
            p.categoryId = categoryId;
            p.name = sp.name();
            p.brand = sp.brand();
            p.description = sp.description();
            p.price = new BigDecimal(sp.price());
            p.originalPrice = new BigDecimal(sp.originalPrice());
            p.discountPercentage = new BigDecimal(sp.discount());
            p.stock = sp.stock();
            p.lowStockThreshold = 5;
            p.color = sp.colors();
            p.size = sp.sizes();
            p.material = sp.material();
            p.fit = sp.fit();
            p.fabric = sp.fabric();
            p.design = sp.design();
            p.productLength = sp.productLength();
            p.occasion = sp.occasion();
            p.imageUrl = sp.imageUrl();
            p.status = "ACTIVE";
            p.approvalStatus = "APPROVED";
            p.featured = sp.featured();
            p.trending = sp.trending();
            p.ratingAvg = new BigDecimal("4.60");
            p.reviewCount = 8;
            p.soldCount = 15L;
            p.viewCount = 42L;
            p.createdAt = LocalDateTime.now();
            p = products.save(p);

            productImages.save(new ProductImage(p.id, sp.imageUrl(), sp.name(), 0, true));

            // Add default color/size variant rows
            String firstColor = sp.colors().split(",")[0].trim();
            String firstSize = sp.sizes().split(",")[0].trim();
            ProductVariant v = new ProductVariant();
            v.productId = p.id;
            v.sku = sp.sku() + "-V1";
            v.color = firstColor;
            v.size = firstSize;
            v.material = sp.material() != null ? sp.material() : sp.fabric();
            v.price = p.price;
            v.stock = p.stock;
            v.imageUrl = sp.imageUrl();
            v.active = true;
            productVariants.save(v);

            InventoryHistory ih = new InventoryHistory();
            ih.productId = p.id;
            ih.sellerId = seller.id;
            ih.changeType = "INITIAL";
            ih.quantityDelta = p.stock;
            ih.stockBefore = 0;
            ih.stockAfter = p.stock;
            ih.note = "Preloaded sample catalog inventory";
            ih.actorId = seller.id;
            inventoryHistory.save(ih);

            priceHistory.save(new ProductPriceHistory(p.id, p.originalPrice, p.price, p.discountPercentage, seller.id));
            seededProducts++;
        }

        if (seededSellers > 0 || seededProducts > 0) {
            log.info("SampleDataBootstrap seeded {} seller(s) and {} product(s).", seededSellers, seededProducts);
        }
    }
}
