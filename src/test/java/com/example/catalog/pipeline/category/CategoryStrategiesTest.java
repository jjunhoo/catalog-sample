package com.example.catalog.pipeline.category;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.catalog.domain.ProductCategory;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CategoryStrategiesTest {

    @Test
    void appliance_usesBrandAndModel() {
        var attrs = new ApplianceCategoryStrategy()
                .extract("삼성 비스포크 냉장고 rf85", "삼성", Map.of("modelName", "RF85"));
        assertEquals("삼성|rf85", attrs.catalogKey());
    }

    @Test
    void appliance_missingModel_usesCoreFallbackToken() {
        var first = new ApplianceCategoryStrategy()
                .extract("삼성 무선청소기 프리미엄", "삼성", Map.of());
        var second = new ApplianceCategoryStrategy()
                .extract("삼성 무선청소기 라이트", "삼성", Map.of());

        assertNotEquals("삼성|", first.catalogKey());
        assertNotEquals("삼성|", second.catalogKey());
        assertNotEquals(first.catalogKey(), second.catalogKey());
    }

    @Test
    void fashion_key() {
        var attrs = new FashionCategoryStrategy()
                .extract("나이키 에어포스1 화이트 270", "나이키",
                        Map.of("productCode", "AF1", "color", "화이트", "size", "270"));
        assertTrue(attrs.catalogKey().contains("af1"));
    }

    @Test
    void fashion_missingProductCode_usesCoreFallbackToken() {
        var first = new FashionCategoryStrategy()
                .extract("나이키 조거 팬츠 블랙 100", "나이키", Map.of("color", "블랙", "size", "100"));
        var second = new FashionCategoryStrategy()
                .extract("나이키 조거 팬츠 그레이 100", "나이키", Map.of("color", "그레이", "size", "100"));

        assertNotEquals("나이키||블랙|100", first.catalogKey());
        assertNotEquals(first.catalogKey(), second.catalogKey());
    }

    @Test
    void food_key() {
        var attrs = new FoodCategoryStrategy()
                .extract("오리온 초코파이 12개", "오리온", Map.of());
        assertEquals(ProductCategory.FOOD, attrs.category());
        assertNotNull(attrs.catalogKey());
    }

    @Test
    void book_prefersIsbn() {
        var attrs = new BookCategoryStrategy()
                .extract("클린 코드", "인사이트",
                        Map.of("isbn", "9788966260959", "author", "로버트 C. 마틴"));
        assertEquals("isbn|9788966260959", attrs.catalogKey());
    }
}
