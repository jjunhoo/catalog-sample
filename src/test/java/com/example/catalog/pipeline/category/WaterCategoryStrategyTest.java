package com.example.catalog.pipeline.category;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ProductCategory;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WaterCategoryStrategyTest {

    @Test
    void extract_samdasoo() {
        var s = new WaterCategoryStrategy();
        var attrs = s.extract("제주 삼다수 2lx6개", "삼다수", Map.of());
        assertEquals(ProductCategory.WATER, attrs.category());
        assertEquals("2", attrs.volume());
        assertEquals("L", attrs.volumeUnit());
        assertEquals(6, attrs.quantity());
        assertTrue(attrs.catalogKey().contains("삼다수"));
        assertFalse(attrs.searchText().isBlank());
    }

    @Test
    void rescore_addsBrandBaselineOnlyWhenBrandMatches() {
        var strategy = new WaterCategoryStrategy();
        var attrs = strategy.extract("아이시스 2l 6개", "아이시스", Map.of());
        var candidateSameBrand = new CatalogDocument(
                1L,
                "WATER",
                "아이시스||2|L|6",
                "아이시스",
                "아이시스 2L 6개",
                "아이시스2l6개",
                Map.of("volume", "2", "volumeUnit", "L", "quantity", "6")
        );
        var candidateDifferentBrand = new CatalogDocument(
                2L,
                "WATER",
                "삼다수||2|L|6",
                "삼다수",
                "삼다수 2L 6개",
                "삼다수2l6개",
                Map.of("volume", "2", "volumeUnit", "L", "quantity", "6")
        );

        double sameBrandScore = strategy.rescore(candidateSameBrand, attrs);
        double differentBrandScore = strategy.rescore(candidateDifferentBrand, attrs);

        assertTrue(sameBrandScore > differentBrandScore);
        assertEquals(0.45, differentBrandScore, 0.0001);
        assertTrue(sameBrandScore >= differentBrandScore + 0.4);
    }
}
