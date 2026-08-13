package com.example.catalog.domain;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ProductCategoryTest {
    @Test
    void from_acceptsEnumName() {
        assertEquals(ProductCategory.WATER, ProductCategory.from("WATER"));
        assertEquals(ProductCategory.BOOK, ProductCategory.from("book"));
    }

    @Test
    void from_rejectsUnknown() {
        assertThrows(IllegalArgumentException.class, () -> ProductCategory.from("생수"));
    }
}
