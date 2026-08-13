package com.example.catalog.web.dto;

import com.example.catalog.domain.MatchStatus;

/**
 * 상품 ingest 파이프라인 처리 결과 응답 DTO.
 * <p>
 * 매칭 상태({@link MatchStatus})와 점수·사유, 확정/후보 카탈로그 정보,
 * 정규화·추출된 속성을 함께 반환한다.
 *
 * @param productId      유입 상품 ID
 * @param status         MATCHED / CREATED / NEEDS_REVIEW
 * @param score          최고 매칭 점수 (없으면 0.0에 가까움)
 * @param reason         결정 사유
 * @param catalogId      연결(또는 후보) 카탈로그 ID
 * @param catalogKey     카탈로그 키
 * @param standardName   표준 상품명
 * @param category       상품 카테고리
 * @param searchText     검색용 텍스트
 * @param attrsJson      추출 속성 JSON
 * @param normalizedName 정규화된 상품명
 * @param brand          추출 브랜드
 * @param volume         용량 표시 문자열 (수치+단위)
 * @param quantity       추출 수량
 */
public record PipelineResultResponse(
        String productId,
        MatchStatus status,
        Double score,
        String reason,
        Long catalogId,
        String catalogKey,
        String standardName,
        String category,
        String searchText,
        String attrsJson,
        String normalizedName,
        String brand,
        String volume,
        Integer quantity
) {
}
