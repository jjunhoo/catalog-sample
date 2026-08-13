package com.example.catalog.web.dto;

import com.example.catalog.domain.ProductCategory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 상품 유입(ingest) 요청 DTO.
 * <p>
 * Kafka 이벤트 payload를 REST로 시뮬레이션할 때 사용한다.
 * {@code productId}, {@code productName}은 필수이고,
 * 브랜드/카테고리/모델명은 속성 추출 보조 정보로 선택 입력한다.
 *
 * @param productId   상품 고유 ID
 * @param productName 원본 상품명 (정규화·속성추출 대상)
 * @param brand       브랜드 (없으면 상품명에서 추출 시도)
 * @param category    카테고리
 * @param modelName   모델명 (확장용, 현재 파이프라인에서는 미사용 가능)
 */
public record ProductIngestRequest(
        @NotBlank String productId,
        @NotBlank String productName,
        @NotNull ProductCategory category,
        String brand,
        String modelName,
        String productCode,
        String color,
        String size,
        String isbn,
        String author,
        String weight,
        String flavor
) {
    public Map<String, String> hints() {
        Map<String, String> hints = new LinkedHashMap<>();
        putIfNotBlank(hints, "brand", brand);
        putIfNotBlank(hints, "modelName", modelName);
        putIfNotBlank(hints, "productCode", productCode);
        putIfNotBlank(hints, "color", color);
        putIfNotBlank(hints, "size", size);
        putIfNotBlank(hints, "isbn", isbn);
        putIfNotBlank(hints, "author", author);
        putIfNotBlank(hints, "weight", weight);
        putIfNotBlank(hints, "flavor", flavor);
        return Map.copyOf(hints);
    }

    private static void putIfNotBlank(Map<String, String> target, String key, String value) {
        if (value != null && !value.isBlank()) {
            target.put(key, value.trim());
        }
    }
}
