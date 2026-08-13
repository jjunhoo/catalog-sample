package com.example.catalog.web.dto;

import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

class ProductIngestRequestValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void missingCategory_causesValidationError() {
        ProductIngestRequest request = new ProductIngestRequest(
                "W1",
                "삼다수 2L 6개",
                null,
                "삼다수",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );

        var violations = validator.validate(request);
        assertTrue(
                violations.stream().anyMatch(v -> "category".equals(v.getPropertyPath().toString())),
                "category 필드 검증 오류가 있어야 합니다."
        );
    }
}
