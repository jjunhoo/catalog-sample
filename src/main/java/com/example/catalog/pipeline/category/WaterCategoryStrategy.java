package com.example.catalog.pipeline.category;

import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ExtractedAttributes;
import com.example.catalog.domain.ProductCategory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class WaterCategoryStrategy implements CategoryStrategy {

    private static final List<String> KNOWN_BRANDS = List.of(
            "삼다수", "아이시스", "백산수", "에비앙", "산펠레그리노", "페리에", "트레비", "씨그램"
    );

    private static final Pattern VOLUME_PATTERN =
            Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(ml|l)(?=$|[^a-z]|x)");

    private static final Pattern QUANTITY_PATTERN =
            Pattern.compile("(?:x|\\s)(\\d+)\\s*개");

    @Override
    public ProductCategory category() {
        return ProductCategory.WATER;
    }

    @Override
    public ExtractedAttributes extract(String normalizedName, String brand, Map<String, String> hints) {
        String resolvedBrand = resolveBrand(normalizedName, brand);
        String volume = null;
        String volumeUnit = null;

        Matcher volumeMatcher = VOLUME_PATTERN.matcher(normalizedName);
        if (volumeMatcher.find()) {
            volume = volumeMatcher.group(1);
            volumeUnit = volumeMatcher.group(2).toUpperCase(Locale.ROOT);
        }

        Integer quantity = 1;
        Matcher quantityMatcher = QUANTITY_PATTERN.matcher(normalizedName);
        if (quantityMatcher.find()) {
            quantity = Integer.parseInt(quantityMatcher.group(1));
        }

        String coreName = normalizedName
                .replaceAll("(\\d+(?:\\.\\d+)?)\\s*(ml|l)(?=$|[^a-z]|x)", " ")
                .replaceAll("(?:x|\\s)\\d+\\s*개", " ")
                .replaceAll("\\b제주\\b", " ")
                .replaceAll("\\s+", " ")
                .trim();

        if (resolvedBrand != null && !resolvedBrand.isBlank()) {
            coreName = coreName.replace(resolvedBrand.toLowerCase(Locale.ROOT), "").trim();
        }
        if (coreName.isBlank() || coreName.equals("x")) {
            coreName = resolvedBrand != null ? resolvedBrand : "unknown";
        }

        String volumeLabel = volume == null ? "" : volume + volumeUnit;
        String qtyLabel = quantity == null || quantity <= 1 ? "" : " " + quantity + "개";
        String namePart = (resolvedBrand != null && resolvedBrand.equalsIgnoreCase(coreName))
                ? resolvedBrand
                : ((resolvedBrand == null ? "" : resolvedBrand + " ") + coreName).trim();
        String standardName = (namePart + " " + volumeLabel + qtyLabel)
                .replaceAll("\\s+", " ")
                .trim();

        String keyCore = (resolvedBrand != null && resolvedBrand.equalsIgnoreCase(coreName)) ? "" : coreName;
        String catalogKey = String.join("|",
                safe(resolvedBrand).toLowerCase(Locale.ROOT),
                safe(keyCore).toLowerCase(Locale.ROOT),
                safe(volume),
                safe(volumeUnit),
                String.valueOf(quantity == null ? 1 : quantity)
        );

        Map<String, String> attrs = new LinkedHashMap<>();
        if (volume != null) {
            attrs.put("volume", volume);
        }
        if (volumeUnit != null) {
            attrs.put("volumeUnit", volumeUnit);
        }
        attrs.put("quantity", String.valueOf(quantity == null ? 1 : quantity));

        String searchText = normalizeText(standardName);

        return new ExtractedAttributes(
                ProductCategory.WATER,
                resolvedBrand,
                coreName,
                catalogKey,
                standardName,
                searchText,
                attrs
        );
    }

    @Override
    public double rescore(CatalogDocument candidate, ExtractedAttributes attrs) {
        double score = 0.0;

        if (equalsIgnoreCase(candidate.brand(), attrs.brand())) {
            score += 0.4;
        }

        if (equalsIgnoreCase(candidate.volume(), attrs.volume())
                && equalsIgnoreCase(candidate.volumeUnit(), attrs.volumeUnit())) {
            score += 0.3;
        }

        if (candidate.quantity() != null && candidate.quantity().equals(attrs.quantity())) {
            score += 0.15;
        }

        String left = normalizeText(candidate.standardName());
        String right = normalizeText(attrs.standardName());
        if (left.equals(right)) {
            score += 0.15;
        } else if (left.contains(normalizeText(attrs.coreName()))
                || right.contains(normalizeText(candidate.standardName()))) {
            score += 0.08;
        }

        return Math.min(score, 0.99);
    }

    private String resolveBrand(String normalizedName, String requestBrand) {
        if (requestBrand != null && !requestBrand.isBlank()) {
            return requestBrand.trim();
        }
        for (String knownBrand : KNOWN_BRANDS) {
            if (normalizedName.contains(knownBrand.toLowerCase(Locale.ROOT))) {
                return knownBrand;
            }
        }
        return null;
    }

    private boolean equalsIgnoreCase(String a, String b) {
        if (a == null || b == null) {
            return false;
        }
        return a.equalsIgnoreCase(b);
    }

    private String normalizeText(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
