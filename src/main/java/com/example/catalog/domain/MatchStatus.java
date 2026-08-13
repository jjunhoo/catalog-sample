package com.example.catalog.domain;

public enum MatchStatus {
    MATCHED,      // 기존 카탈로그에 매핑
    CREATED,      // 신규 카탈로그 생성
    NEEDS_REVIEW  // 검수 대기
}
