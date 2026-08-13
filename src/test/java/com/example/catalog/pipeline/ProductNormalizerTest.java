package com.example.catalog.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProductNormalizerTest {

    private final ProductNormalizer normalizer = new ProductNormalizer();

    @Test
    void normalize_waterProductName() {
        String result = normalizer.normalize("[이벤트] 제주 삼다수 2리터*6입 무라벨");
        assertTrue(result.contains("삼다수"));
        assertTrue(result.contains("2l"));
        assertTrue(result.contains("6개"));
        assertEquals(false, result.contains("이벤트"));
        assertEquals(false, result.contains("무라벨"));
    }
}
