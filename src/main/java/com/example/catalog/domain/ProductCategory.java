package com.example.catalog.domain;

public enum ProductCategory {
    WATER, APPLIANCE, FASHION, FOOD, BOOK;

    public static ProductCategory from(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("category is required");
        }
        return ProductCategory.valueOf(raw.trim().toUpperCase());
    }
}
