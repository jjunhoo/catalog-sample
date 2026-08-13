package com.example.catalog.web.dto;

import com.example.catalog.domain.Catalog;
import java.time.Instant;

/**
 * 표준 카탈로그 조회 응답 DTO.
 * <p>
 * 도메인 엔티티 {@link Catalog}를 API 응답용으로 변환한다.
 *
 * @param id           카탈로그 ID
 * @param catalogKey   정규화된 식별 키 (브랜드+용량+수량 등)
 * @param standardName 표준 상품명
 * @param brand        브랜드
 * @param volume       용량 수치 (예: 2)
 * @param volumeUnit   용량 단위 (예: L)
 * @param quantity     입수/묶음 수량 (예: 6)
 * @param category     카테고리
 * @param attrsJson    카테고리별 속성 JSON
 * @param searchText   검색용 텍스트
 * @param createdAt    생성 시각
 */
public record CatalogResponse(
        Long id,
        String catalogKey,
        String standardName,
        String brand,
        String volume,
        String volumeUnit,
        Integer quantity,
        String category,
        String attrsJson,
        String searchText,
        Instant createdAt
) {
    /**
     * 도메인 엔티티 → 응답 DTO 변환.
     *
     * @param catalog 카탈로그 엔티티
     * @return API 응답 DTO
     */
    public static CatalogResponse from(Catalog catalog) {
        return new CatalogResponse(
                catalog.getId(),
                catalog.getCatalogKey(),
                catalog.getStandardName(),
                catalog.getBrand(),
                catalog.getVolume(),
                catalog.getVolumeUnit(),
                catalog.getQuantity(),
                catalog.getCategory(),
                catalog.getAttrsJson(),
                catalog.getSearchText(),
                catalog.getCreatedAt()
        );
    }
}
