package com.example.catalog.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.catalog.domain.ProductCategory;
import com.example.catalog.pipeline.category.FoodCategoryStrategy;
import com.example.catalog.pipeline.category.WaterCategoryStrategy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CategoryAttributeExtractorTest {

    @Test
    void dispatchesToWaterStrategy() {
        var extractor = new CategoryAttributeExtractor(List.of(
                new WaterCategoryStrategy(),
                new FoodCategoryStrategy()
        ));

        var attrs = extractor.extract(ProductCategory.WATER, "제주 삼다수 2lx6개", "삼다수", Map.of());

        assertEquals(ProductCategory.WATER, attrs.category());
        assertEquals("2", attrs.volume());
        assertEquals("L", attrs.volumeUnit());
        assertEquals(6, attrs.quantity());
    }

    @Test
    void strategyReturnsConfiguredInstance() {
        var extractor = new CategoryAttributeExtractor(List.of(new WaterCategoryStrategy()));

        var strategy = extractor.strategy(ProductCategory.WATER);

        assertInstanceOf(WaterCategoryStrategy.class, strategy);
    }

    @Test
    void strategyThrowsWhenCategoryMissing() {
        var extractor = new CategoryAttributeExtractor(List.of(new WaterCategoryStrategy()));

        assertThrows(IllegalArgumentException.class, () -> extractor.strategy(ProductCategory.FOOD));
    }
}
