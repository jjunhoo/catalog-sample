package com.example.catalog.domain;

import java.util.Map;

public record CatalogDocument(
        Long catalogId,
        String category,
        String catalogKey,
        String brand,
        String standardName,
        String searchText,
        Map<String, String> attrs
) {
    public String attr(String key) {
        return attrs == null ? null : attrs.get(key);
    }

    public String volume() {
        return attr("volume");
    }

    public String volumeUnit() {
        return attr("volumeUnit");
    }

    public Integer quantity() {
        String q = attr("quantity");
        if (q == null || q.isBlank()) {
            return 1;
        }
        return Integer.parseInt(q);
    }
}
