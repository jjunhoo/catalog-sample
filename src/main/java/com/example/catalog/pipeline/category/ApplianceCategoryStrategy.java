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
public class ApplianceCategoryStrategy implements CategoryStrategy {

    private static final Pattern MODEL_PATTERN =
            Pattern.compile("(?i)\\b([a-z]{1,8}\\d{2,}[a-z0-9-]*)\\b");

    @Override
    public ProductCategory category() {
        return ProductCategory.APPLIANCE;
    }

    @Override
    public ExtractedAttributes extract(String normalizedName, String brand, Map<String, String> hints) {
        String resolvedBrand = safeTrim(brand);
        String modelName = safeTrim(hints.get("modelName"));
        if (modelName == null) {
            Matcher matcher = MODEL_PATTERN.matcher(normalizedName);
            if (matcher.find()) {
                modelName = matcher.group(1);
            }
        }
        String modelLower = modelName == null ? "" : modelName.toLowerCase(Locale.ROOT);

        String coreName = normalizedName;
        if (resolvedBrand != null && !resolvedBrand.isBlank()) {
            coreName = coreName.replace(resolvedBrand.toLowerCase(Locale.ROOT), " ");
        }
        if (modelName != null && !modelName.isBlank()) {
            coreName = coreName.replace(modelName.toLowerCase(Locale.ROOT), " ");
        }
        coreName = coreName.replaceAll("\\s+", " ").trim();
        if (coreName.isBlank()) {
            coreName = resolvedBrand != null ? resolvedBrand : normalizedName;
        }

        String keyModel = modelLower;
        if (keyModel.isBlank()) {
            keyModel = buildFallbackToken(coreName);
        }
        if (keyModel.isBlank()) {
            keyModel = buildFallbackToken(normalizedName);
        }

        String catalogKey = safe(resolvedBrand).toLowerCase(Locale.ROOT) + "|" + keyModel;
        String standardName = (safe(resolvedBrand) + " " + coreName + " " + safe(modelName))
                .replaceAll("\\s+", " ")
                .trim();

        Map<String, String> attrs = new LinkedHashMap<>();
        if (modelName != null && !modelName.isBlank()) {
            attrs.put("modelName", modelName);
        }

        return new ExtractedAttributes(
                ProductCategory.APPLIANCE,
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

        if (equalsIgnoreCase(candidate.attr("modelName"), attrs.attr("modelName"))) {
            score += 0.5;
        }
        if (equalsIgnoreCase(candidate.brand(), attrs.brand())) {
            score += 0.4;
        }
        String left = normalizeText(candidate.standardName());
        String right = normalizeText(attrs.standardName());
        if (!left.isBlank() && !right.isBlank() && (left.equals(right) || left.contains(right) || right.contains(left))) {
            score += 0.1;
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
