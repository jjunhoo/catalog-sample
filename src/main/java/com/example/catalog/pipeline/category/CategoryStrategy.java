package com.example.catalog.pipeline.category;

import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ExtractedAttributes;
import com.example.catalog.domain.ProductCategory;
import java.util.Map;

public interface CategoryStrategy {

    ProductCategory category();

    ExtractedAttributes extract(String normalizedName, String brand, Map<String, String> hints);

    double rescore(CatalogDocument candidate, ExtractedAttributes attrs);
}
