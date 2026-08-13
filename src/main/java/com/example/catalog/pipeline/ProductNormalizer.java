package com.example.catalog.pipeline;

import org.springframework.stereotype.Component;

/**
 * 파이프라인 1단계: 상품명 정규화.
 * <pre>
 * 1단계 ProductNormalizer  → 2단계 CategoryAttributeExtractor → 3단계 CatalogMatcher
 * </pre>
 * - 이벤트/광고 문구 제거
 * - 단위 통일 (리터/ml → L/ml)
 * - 수량 표기 통일
 * - 공백 정리
 * <p>
 * 예시:
 * <pre>
 * 입력: "[이벤트] 제주 삼다수 2리터*6입 무라벨"
 * 출력: "제주 삼다수 2lx6개"
 *
 * 입력: "삼다수 2L × 6병"
 * 출력: "삼다수 2l x 6개"
 *
 * 입력: "[특가]★아이시스 500ml 20팩"
 * 출력: "아이시스 500ml 20개"
 * </pre>
 */
@Component
public class ProductNormalizer {

    /**
     * 원본 상품명을 매칭 가능한 형태로 정규화한다.
     *
     * @param rawName 원본 상품명
     * @return 정규화된 상품명
     */
    public String normalize(String rawName) {
        if (rawName == null) {
            return "";
        }

        String name = rawName.toLowerCase();
        name = name.replaceAll("\\[(이벤트|특가|행사|광고)\\]", " ");
        name = name.replaceAll("[★☆◆◇●○♥♡]", " ");
        name = name.replaceAll("무라벨|유라벨|랜덤발송", " ");
        name = name.replace('×', 'x');
        name = name.replace('*', 'x');
        name = name.replaceAll("(\\d+)\\s*리터", "$1l");
        name = name.replaceAll("(\\d+)\\s*ltr", "$1l");
        name = name.replaceAll("(\\d+)\\s*ml", "$1ml");
        name = name.replaceAll("(\\d+)\\s*입", "$1개");
        name = name.replaceAll("(\\d+)\\s*병", "$1개");
        name = name.replaceAll("(\\d+)\\s*팩", "$1개");
        name = name.replaceAll("[^0-9a-z가-힣x.\\s]", " ");
        name = name.replaceAll("\\s+", " ").trim();
        return name;
    }
}
