package com.example.catalog.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.catalog.domain.Catalog;
import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ExtractedAttributes;
import com.example.catalog.domain.ProductCategory;
import com.example.catalog.pipeline.CatalogMatcher.MatchCandidate;
import com.example.catalog.pipeline.category.CategoryStrategy;
import com.example.catalog.pipeline.category.WaterCategoryStrategy;
import com.example.catalog.repo.CatalogRepository;
import com.example.catalog.search.CandidateSearch;
import com.example.catalog.search.InMemoryCandidateSearch;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CatalogMatcherTest {

    @Mock
    private CatalogRepository catalogRepository;

    @Mock
    private CandidateSearch candidateSearch;

    @Mock
    private CategoryStrategy strategy;

    private CatalogMatcher matcher;

    @BeforeEach
    void setUp() {
        matcher = new CatalogMatcher(catalogRepository, candidateSearch, 10);
    }

    @Test
    void findBestMatch_exactCatalogKeyWins() {
        ExtractedAttributes attrs = waterAttrs("brand|water|2|L|6");
        Catalog exact = catalog(1L, "brand|water|2|L|6", "Brand Water 2L 6개");
        when(catalogRepository.findByCatalogKey(attrs.catalogKey())).thenReturn(Optional.of(exact));

        Optional<MatchCandidate> result = matcher.findBestMatch(attrs, strategy);

        assertTrue(result.isPresent());
        assertEquals(1.0, result.get().score());
        assertEquals(exact, result.get().catalog());
        verify(candidateSearch, never()).search(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void findBestMatch_rescoresCandidatesAndPicksMax() {
        ExtractedAttributes attrs = waterAttrs("brand|water|2|L|6");
        CatalogDocument doc1 = new CatalogDocument(10L, "WATER", "c1", "Brand", "Brand Water 2L", "brand water 2l", Map.of("quantity", "1"));
        CatalogDocument doc2 = new CatalogDocument(20L, "WATER", "c2", "Brand", "Brand Water 2L 6개", "brand water 2l 6", Map.of("quantity", "6"));
        Catalog cat1 = catalog(10L, "c1", "Brand Water 2L");
        Catalog cat2 = catalog(20L, "c2", "Brand Water 2L 6개");

        when(catalogRepository.findByCatalogKey(attrs.catalogKey())).thenReturn(Optional.empty());
        when(candidateSearch.search(ProductCategory.WATER, attrs.searchText(), attrs.brand(), 10))
                .thenReturn(List.of(doc1, doc2));
        when(catalogRepository.findById(10L)).thenReturn(Optional.of(cat1));
        when(catalogRepository.findById(20L)).thenReturn(Optional.of(cat2));
        when(strategy.rescore(doc1, attrs)).thenReturn(0.61);
        when(strategy.rescore(doc2, attrs)).thenReturn(0.92);

        Optional<MatchCandidate> result = matcher.findBestMatch(attrs, strategy);

        assertTrue(result.isPresent());
        assertEquals(cat2, result.get().catalog());
        assertEquals(0.92, result.get().score());
    }

    @Test
    void findBestMatch_rescoresEsCandidatesWithRealSearchAndStrategy() {
        InMemoryCandidateSearch search = new InMemoryCandidateSearch();
        WaterCategoryStrategy strategy = new WaterCategoryStrategy();
        CatalogMatcher integrationMatcher = new CatalogMatcher(catalogRepository, search, 10);

        ExtractedAttributes attrs = new ExtractedAttributes(
                ProductCategory.WATER,
                "Brand",
                "Water",
                "brand|water|2|L|6",
                "Brand Water 2L 6개",
                "brand water",
                Map.of("volume", "2", "volumeUnit", "L", "quantity", "6")
        );
        CatalogDocument weaker = new CatalogDocument(
                10L, "WATER", "c1", "Brand", "Brand Water 2L", "brand water 2l",
                Map.of("volume", "2", "volumeUnit", "L", "quantity", "1")
        );
        CatalogDocument stronger = new CatalogDocument(
                20L, "WATER", "c2", "Brand", "Brand Water 2L 6개", "brand water 2l 6",
                Map.of("volume", "2", "volumeUnit", "L", "quantity", "6")
        );
        search.add(weaker);
        search.add(stronger);

        Catalog catWeaker = catalog(10L, "c1", "Brand Water 2L");
        Catalog catStronger = catalog(20L, "c2", "Brand Water 2L 6개");

        when(catalogRepository.findByCatalogKey(attrs.catalogKey())).thenReturn(Optional.empty());
        when(catalogRepository.findById(10L)).thenReturn(Optional.of(catWeaker));
        when(catalogRepository.findById(20L)).thenReturn(Optional.of(catStronger));

        Optional<MatchCandidate> result = integrationMatcher.findBestMatch(attrs, strategy);

        assertTrue(result.isPresent());
        assertEquals(catStronger, result.get().catalog());
        assertEquals(strategy.rescore(stronger, attrs), result.get().score());
        assertTrue(result.get().score() > strategy.rescore(weaker, attrs));
    }

    @Test
    void findBestMatch_returnsEmptyWhenNoExactAndNoCandidate() {
        ExtractedAttributes attrs = waterAttrs("brand|water|2|L|6");
        when(catalogRepository.findByCatalogKey(attrs.catalogKey())).thenReturn(Optional.empty());
        when(candidateSearch.search(ProductCategory.WATER, attrs.searchText(), attrs.brand(), 10))
                .thenReturn(List.of());

        Optional<MatchCandidate> result = matcher.findBestMatch(attrs, strategy);

        assertTrue(result.isEmpty());
    }

    private ExtractedAttributes waterAttrs(String catalogKey) {
        return new ExtractedAttributes(
                ProductCategory.WATER,
                "Brand",
                "Water",
                catalogKey,
                "Brand Water 2L 6개",
                "brand water 2l 6",
                Map.of("volume", "2", "volumeUnit", "L", "quantity", "6")
        );
    }

    private Catalog catalog(Long id, String key, String name) {
        Catalog catalog = new Catalog(key, name, "Brand", "2", "L", 6, "WATER", "{}", "brand water");
        setId(catalog, id);
        return catalog;
    }

    private void setId(Catalog catalog, Long id) {
        try {
            Field field = Catalog.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(catalog, id);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Failed to set catalog id in test", exception);
        }
    }
}
