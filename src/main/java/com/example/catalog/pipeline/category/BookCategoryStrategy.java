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
public class BookCategoryStrategy implements CategoryStrategy {

    private static final Pattern ISBN_PATTERN = Pattern.compile("\\b(97[89]\\d{10})\\b");

    @Override
    public ProductCategory category() {
        return ProductCategory.BOOK;
    }

    @Override
    public ExtractedAttributes extract(String normalizedName, String brand, Map<String, String> hints) {
        String isbn = safeTrim(hints.get("isbn"));
        if (isbn == null) {
            Matcher matcher = ISBN_PATTERN.matcher(normalizedName);
            if (matcher.find()) {
                isbn = matcher.group(1);
            }
        }
        String author = safeTrim(hints.get("author"));
        String title = normalizedName == null ? "" : normalizedName.trim();

        String catalogKey;
        if (isbn != null) {
            catalogKey = "isbn|" + isbn;
        } else {
            catalogKey = String.join("|",
                    "title",
                    safe(author).toLowerCase(Locale.ROOT),
                    title.toLowerCase(Locale.ROOT)
            );
        }

        Map<String, String> attrs = new LinkedHashMap<>();
        if (isbn != null) {
            attrs.put("isbn", isbn);
        }
        if (author != null) {
            attrs.put("author", author);
        }
        attrs.put("title", title);

        return new ExtractedAttributes(
                ProductCategory.BOOK,
                brand,
                title,
                catalogKey,
                title,
                normalizeText(title),
                attrs
        );
    }

    @Override
    public double rescore(CatalogDocument candidate, ExtractedAttributes attrs) {
        String incomingIsbn = attrs.attr("isbn");
        String candidateIsbn = candidate.attr("isbn");
        if (incomingIsbn != null && candidateIsbn != null && incomingIsbn.equals(candidateIsbn)) {
            return 0.99;
        }
        if (incomingIsbn != null) {
            return 0.0;
        }

        double score = 0.0;
        if (equalsIgnoreCase(candidate.attr("author"), attrs.attr("author"))) {
            score += 0.4;
        }

        String left = normalizeText(candidate.standardName());
        String right = normalizeText(attrs.standardName());
        if (!left.isBlank() && !right.isBlank() && (left.equals(right) || left.contains(right) || right.contains(left))) {
            score += 0.6;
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
