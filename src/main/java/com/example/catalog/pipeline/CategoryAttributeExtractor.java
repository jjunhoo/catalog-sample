package com.example.catalog.pipeline;

import com.example.catalog.domain.ExtractedAttributes;
import com.example.catalog.domain.ProductCategory;
import com.example.catalog.pipeline.category.CategoryStrategy;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class CategoryAttributeExtractor {

    private final Map<ProductCategory, CategoryStrategy> strategies;

    public CategoryAttributeExtractor(List<CategoryStrategy> strategyList) {
        EnumMap<ProductCategory, CategoryStrategy> mapped = new EnumMap<>(ProductCategory.class);
        for (CategoryStrategy strategy : strategyList) {
            CategoryStrategy previous = mapped.put(strategy.category(), strategy);
            if (previous != null) {
                throw new IllegalStateException("Duplicate strategy for category: " + strategy.category());
            }
        }
        this.strategies = Map.copyOf(mapped);
    }

    public ExtractedAttributes extract(
            ProductCategory category,
            String normalizedName,
            String brand,
            Map<String, String> hints
    ) {
        return strategy(category).extract(normalizedName, brand, hints == null ? Map.of() : hints);
    }

    public CategoryStrategy strategy(ProductCategory category) {
        ProductCategory resolved = Objects.requireNonNull(category, "category is required");
        CategoryStrategy strategy = strategies.get(resolved);
        if (strategy == null) {
            throw new IllegalArgumentException("No strategy configured for category: " + resolved);
        }
        return strategy;
    }
}
