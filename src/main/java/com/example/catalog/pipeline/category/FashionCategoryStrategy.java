package com.example.catalog.pipeline.category;

import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ExtractedAttributes;
import com.example.catalog.domain.ProductCategory;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class FashionCategoryStrategy implements CategoryStrategy {

    private static final Pattern PRODUCT_CODE_PATTERN =
            Pattern.compile("(?i)\\b([a-z]{1,8}[0-9]{1,}[a-z0-9-]*)\\b");

    private static final Pattern SIZE_PATTERN = Pattern.compile("\\b(\\d{2,3})\\b");

    @Override
    public ProductCategory category() {
        return ProductCategory.FASHION;
    }

    @Override
    public ExtractedAttributes extract(String normalizedName, String brand, Map<String, String> hints) {
        String resolvedBrand = safeTrim(brand);
        String productCode = safeTrim(hints.get("productCode"));
        if (productCode == null) {
            Matcher matcher = PRODUCT_CODE_PATTERN.matcher(normalizedName);
            if (matcher.find()) {
                productCode = matcher.group(1);
            }
        }

        String color = safeTrim(hints.get("color"));
        String size = safeTrim(hints.get("size"));
        if (size == null) {
            Matcher matcher = SIZE_PATTERN.matcher(normalizedName);
            if (matcher.find()) {
                size = matcher.group(1);
            }
        }

        String coreName = normalizedName;
        if (resolvedBrand != null) {
            coreName = coreName.replace(resolvedBrand.toLowerCase(Locale.ROOT), " ");
        }
        if (productCode != null) {
            coreName = coreName.replace(productCode.toLowerCase(Locale.ROOT), " ");
        }
        if (color != null) {
            coreName = coreName.replace(color.toLowerCase(Locale.ROOT), " ");
        }
        if (size != null) {
            coreName = coreName.replace(size, " ");
        }
        coreName = coreName.replaceAll("\\s+", " ").trim();
        if (coreName.isBlank()) {
            coreName = normalizedName;
        }

        String keyProductCode = safe(productCode).toLowerCase(Locale.ROOT);
        if (keyProductCode.isBlank()) {
            keyProductCode = buildFallbackToken(coreName);
        }
        if (keyProductCode.isBlank()) {
            keyProductCode = buildFallbackToken(normalizedName);
        }

        String catalogKey = String.join("|",
                safe(resolvedBrand).toLowerCase(Locale.ROOT),
                keyProductCode,
                safe(color).toLowerCase(Locale.ROOT),
                safe(size).toLowerCase(Locale.ROOT)
        );

        String standardName = String.join(" ",
                safe(resolvedBrand), coreName, safe(productCode), safe(color), safe(size))
                .replaceAll("\\s+", " ")
                .trim();

        Map<String, String> attrs = new LinkedHashMap<>();
        if (productCode != null) {
            attrs.put("productCode", productCode);
        }
        if (color != null) {
            attrs.put("color", color);
        }
        if (size != null) {
            attrs.put("size", size);
        }

        return new ExtractedAttributes(
                ProductCategory.FASHION,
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

        if (equalsIgnoreCase(candidate.attr("productCode"), attrs.attr("productCode"))) {
            score += 0.4;
        }
        if (equalsIgnoreCase(candidate.attr("color"), attrs.attr("color"))) {
            score += 0.2;
        }
        if (equalsIgnoreCase(candidate.attr("size"), attrs.attr("size"))) {
            score += 0.2;
        }
        if (equalsIgnoreCase(candidate.brand(), attrs.brand())) {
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

    private String buildFallbackToken(String value) {
        String normalized = normalizeText(value).replaceAll("[^\\p{L}\\p{N}]+", "");
        if (normalized.isBlank()) {
            return "";
        }
        String snippet = normalized.length() > 12 ? normalized.substring(0, 12) : normalized;
        int hash = normalized.getBytes(StandardCharsets.UTF_8).length ^ normalized.hashCode();
        return snippet + "-" + Integer.toHexString(hash);
    }

    private boolean equalsIgnoreCase(String left, String right) {
        if (left == null || right == null) {
            return false;
        }
        return left.equalsIgnoreCase(right);
    }
}
