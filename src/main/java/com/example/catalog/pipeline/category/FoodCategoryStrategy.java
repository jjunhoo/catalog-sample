package com.example.catalog.pipeline.category;

import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ExtractedAttributes;
import com.example.catalog.domain.ProductCategory;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class FoodCategoryStrategy implements CategoryStrategy {

    private static final Pattern WEIGHT_PATTERN =
            Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(g|kg|ml|l)");
    private static final Pattern QUANTITY_PATTERN =
            Pattern.compile("(\\d+)\\s*(개|입|봉|팩)");

    @Override
    public ProductCategory category() {
        return ProductCategory.FOOD;
    }

    @Override
    public ExtractedAttributes extract(String normalizedName, String brand, Map<String, String> hints) {
        String resolvedBrand = safeTrim(brand);
        String weight = safeTrim(hints.get("weight"));
        String flavor = safeTrim(hints.get("flavor"));
        if (weight == null) {
            Matcher matcher = WEIGHT_PATTERN.matcher(normalizedName);
            if (matcher.find()) {
                weight = matcher.group(1) + matcher.group(2).toUpperCase(Locale.ROOT);
            }
        }

        String quantity = "1";
        Matcher quantityMatcher = QUANTITY_PATTERN.matcher(normalizedName);
        if (quantityMatcher.find()) {
            quantity = quantityMatcher.group(1);
        }

        String coreName = normalizedName
                .replaceAll("(\\d+(?:\\.\\d+)?)\\s*(g|kg|ml|l)", " ")
                .replaceAll("(\\d+)\\s*(개|입|봉|팩)", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (resolvedBrand != null) {
            coreName = coreName.replace(resolvedBrand.toLowerCase(Locale.ROOT), "").trim();
        }
        if (coreName.isBlank()) {
            coreName = normalizedName;
        }

        String catalogKey = String.join("|",
                safe(resolvedBrand).toLowerCase(Locale.ROOT),
                coreName.toLowerCase(Locale.ROOT),
                safe(flavor).toLowerCase(Locale.ROOT),
                safe(weight).toLowerCase(Locale.ROOT),
                quantity
        );

        String standardName = (safe(resolvedBrand) + " " + coreName + " " + safe(flavor) + " " + safe(weight) + " " + quantity + "개")
                .replaceAll("\\s+", " ")
                .trim();

        Map<String, String> attrs = new LinkedHashMap<>();
        if (weight != null) {
            attrs.put("weight", weight);
        }
        if (flavor != null) {
            attrs.put("flavor", flavor);
        }
        attrs.put("quantity", quantity);

        return new ExtractedAttributes(
                ProductCategory.FOOD,
                resolvedBrand,
                coreName,
                catalogKey,
                standardName,
                normalizeText(standardName),
                attrs
        );
    }

    @Override
    public double rescore(CatalogDocument candidate, ExtractedAttributes attrs) {
        double score = 0.0;

        if (equalsIgnoreCase(candidate.brand(), attrs.brand())) {
            score += 0.4;
        }
        if (equalsIgnoreCase(candidate.attr("weight"), attrs.attr("weight"))) {
            score += 0.2;
        }
        if (equalsIgnoreCase(candidate.attr("quantity"), attrs.attr("quantity"))) {
            score += 0.2;
        }

        String left = normalizeText(candidate.standardName());
        String right = normalizeText(attrs.standardName());
        if (!left.isBlank() && !right.isBlank() && (left.equals(right) || left.contains(right) || right.contains(left))) {
            score += 0.2;
        }

        return Math.min(score, 0.99);
    }

    private String safeTrim(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String normalizeText(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    private boolean equalsIgnoreCase(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        return left.equalsIgnoreCase(right);
    }
}
