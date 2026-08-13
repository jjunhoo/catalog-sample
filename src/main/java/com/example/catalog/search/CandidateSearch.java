package com.example.catalog.search;

import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ProductCategory;
import java.util.List;

public interface CandidateSearch {
    List<CatalogDocument> search(ProductCategory category, String searchText, String brand, int size);
}
