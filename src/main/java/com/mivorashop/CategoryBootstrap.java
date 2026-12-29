package com.mivorashop;

import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class CategoryBootstrap {

    @Bean
    CommandLineRunner seedMarketplaceCategories(CategoryRepository categories) {
        return args -> {
            List<Category> defaults = List.of(
                    categoryWithSpec("Clothing", "Clothing and textiles", "size,color,material,fit"),
                    categoryWithSpec("Sarees", "Traditional silk, cotton, and designer sarees", "fabric,design,color,productLength,occasion"),
                    categoryWithSpec("Shoes", "Footwear, sneakers, heels, and formal shoes", "size,color,material,brand"),
                    categoryWithSpec("Stationery", "Stationery and office supplies", "brand,material,color"),
                    categoryWithSpec("Grocery", "Groceries and market items", "brand,weight"),
                    categoryWithSpec("Home & Kitchen", "Home, kitchen and household", "material,color,brand"),
                    categoryWithSpec("Accessories", "Fashion and personal accessories", "material,color,occasion"),
                    categoryWithSpec("Electronics", "Electronics and accessories", "brand,warranty,color"),
                    categoryWithSpec("Personal Care", "Personal care products", "brand,skinType"),
                    categoryWithSpec("Other", "Other general merchandise", "brand,color,material"));

            for (Category category : defaults) {
                var existing = categories.findByNameIgnoreCase(category.name);
                if (existing.isEmpty()) {
                    categories.save(category);
                } else if (existing.get().specTemplate == null) {
                    Category found = existing.get();
                    found.specTemplate = category.specTemplate;
                    categories.save(found);
                }
            }
        };
    }

    private Category categoryWithSpec(String name, String description, String specTemplate) {
        Category c = new Category(name, description);
        c.specTemplate = specTemplate;
        return c;
    }
}
