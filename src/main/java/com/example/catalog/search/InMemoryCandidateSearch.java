package com.example.catalog.search;

import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ProductCategory;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 테스트에서 사용할 수 있는 메모리 기반 후보 검색기.
 * 스프링 빈으로 등록하지 않으므로 운영 빈을 대체하지 않는다.
 */
public class InMemoryCandidateSearch implements CandidateSearch {

    private final List<CatalogDocument> documents = new ArrayList<>();

    public void add(CatalogDocument document) {
        if (document != null) {
            documents.add(document);
        }
    }

    public void addAll(List<CatalogDocument> docs) {
        if (docs == null) {
            return;
        }
        docs.forEach(this::add);
    }

    public void clear() {
        documents.clear();
    }

    @Override
    public List<CatalogDocument> search(ProductCategory category, String searchText, String brand, int size) {
        String normalizedBrand = normalize(brand);
        String normalizedSearch = normalize(searchText);
        int limit = size > 0 ? size : documents.size();

        return documents.stream()
                .filter(Objects::nonNull)
                .filter(document -> category == null || category.name().equalsIgnoreCase(document.category()))
                .filter(document -> normalizedBrand.isBlank()
                        || normalize(document.brand()).contains(normalizedBrand))
                .filter(document -> normalizedSearch.isBlank()
                        || normalize(document.searchText()).contains(normalizedSearch)
                        || normalize(document.standardName()).contains(normalizedSearch))
                .limit(limit)
                .toList();
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).trim();
    }
}
