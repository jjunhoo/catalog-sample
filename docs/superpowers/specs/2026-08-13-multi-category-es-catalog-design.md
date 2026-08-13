# Multi-Category Catalog Matching with Elasticsearch

**Date:** 2026-08-13  
**Status:** Approved for implementation planning  
**Repo:** catalog-sample

## Problem

현재 파이프라인은 생수 중심 규칙(브랜드·용량·수량)으로 속성 추출·매칭한다.  
생수 / 가전 / 패션 / 식품 / 도서처럼 카테고리마다 핵심 속성이 다르면 공통 룰로 전상품군을 커버하기 어렵다.

## Goals

1. 카테고리별 스키마 + Strategy로 속성 추출·catalogKey·스코어링을 분리한다.
2. 후보 검색은 Elasticsearch BM25(+ category filter)로 수행한다. (벡터/임베딩 제외)
3. Docker Compose로 **앱과 ES를 같은 라이프사이클**로 기동·종료한다.
4. 기존 MATCHED / CREATED / NEEDS_REVIEW 임계값 분기는 유지한다.

## Non-Goals

- Dense vector / 임베딩 유사도
- Kafka 실제 연동
- PostgreSQL 등 외부 RDB (샘플은 H2 유지)
- 카테고리 자동 분류(요청의 category 필수)

## Architecture

```text
docker compose up
 ├─ elasticsearch:9200  (healthcheck)
 └─ catalog-app:8080    (depends_on ES healthy)
        │
        ▼ ingest
 ProductNormalizer (공통)
        ▼
 CategoryAttributeExtractor → CategoryStrategy (5)
        ▼
 CatalogMatcher
   1) DB catalogKey exact
   2) ES BM25 candidates (category filter)
   3) Strategy rescore → best
        ▼
 thresholds → MATCHED | CREATED | NEEDS_REVIEW
        ▼
 H2 persist + ES upsert (created/matched catalog)
```

## Domain

### ProductCategory

`WATER` | `APPLIANCE` | `FASHION` | `FOOD` | `BOOK`

### Category key attributes

| Category | Primary attributes for catalogKey |
|----------|-----------------------------------|
| WATER | brand, volume, volumeUnit, quantity |
| APPLIANCE | brand, modelName |
| FASHION | brand, productCode, color, size |
| FOOD | brand, weight (or volume), option/flavor, quantity |
| BOOK | isbn (fallback: title + author) |

### Catalog (JPA)

기존 필드 유지 + 확장:

- `category` → enum code 문자열 (`WATER` 등). 기존 `"생수"` 값은 샘플 전환 시 `WATER`로 맞춤
- `attrsJson` — 카테고리별 속성 JSON
- `searchText` — ES 색인/검색용 텍스트

기존 `volume` / `volumeUnit` / `quantity` / `brand`는 WATER 등 공통 조회 편의용으로 유지 가능.  
카테고리 전용 값은 `attrsJson`에 저장.

### ExtractedAttributes

- `category`, `brand`, `coreName`, `catalogKey`, `standardName`, `searchText`
- `Map<String, String> attrs` — modelName, isbn, productCode, color, size, weight 등
- WATER 호환용 volume/volumeUnit/quantity는 attrs 또는 전용 필드로 유지

### ProductIngestRequest

- 필수: `productId`, `productName`, `category`
- 선택: `brand`, `modelName`, `isbn`, `productCode`, `color`, `size`, `author`, `weight` 등  
  → Strategy가 읽어 attrs로 정규화

## Components

### ProductNormalizer

카테고리 무관 공통 정규화(이벤트 문구 제거, 단위/수량 표기, 공백).

### CategoryAttributeExtractor

`ProductCategory` → `CategoryStrategy` 디스패치.

각 Strategy 책임:

1. 정규화명 + request 필드에서 attrs 추출
2. `catalogKey`, `standardName`, `searchText` 생성
3. (Matcher용) 카테고리별 후보 재스코어링

### CatalogMatcher

1. `catalogRepository.findByCatalogKey` → score 1.0
2. 없으면 `ElasticsearchCandidateSearch.search(category, searchText, brand, size=N)`
3. Strategy `rescore(catalogDoc, attrs)`로 최고점 선택
4. ES 장애 시: 로그 + 후보 없음 처리 (앱 비정상 종료 금지). exact key만 성공 가능 → 없으면 CREATED 경로

### CatalogIndexService

CREATED / MATCHED 시 ES 문서 upsert. 앱 기동 시 인덱스 없으면 생성.

### CatalogPipelineService

기존 임계값 로직 유지:

- `score >= auto-threshold` → MATCHED
- `score < review-threshold` 또는 후보 없음 → CREATED
- 그 사이 → NEEDS_REVIEW

재ingest 시 동일 productId 매핑 삭제 후 재처리(현행 유지).

## Elasticsearch

### Index: `catalogs`

문서 예시:

```json
{
  "catalogId": 1,
  "category": "WATER",
  "catalogKey": "삼다수||2|L|6",
  "brand": "삼다수",
  "standardName": "삼다수 2L 6개",
  "searchText": "삼다수 2l 6개",
  "attrs": { "volume": "2", "volumeUnit": "L", "quantity": "6" }
}
```

쿼리: `bool` filter `term category` + `multi_match` on `searchText`, `standardName`, `brand`, `catalogKey` (BM25).

클라이언트: Spring Boot 4 호환 Elasticsearch Java API Client (또는 spring-data-elasticsearch).  
샘플 범위에서는 Java API Client + 얇은 `ElasticsearchCandidateSearch` 구현으로 충분.

## Docker lifecycle

`docker-compose.yml`:

- `elasticsearch` — official image, single-node, security disabled for local sample, healthcheck on `/_cluster/health`
- `app` — build from `Dockerfile` (multi-stage Maven → JRE 17), `depends_on: condition: service_healthy`, publish `8080`
- env: `SPRING_ELASTICSEARCH_URIS=http://elasticsearch:9200`

명령:

```bash
docker compose up --build   # start both
docker compose down         # stop both
```

로컬 앱만 실행 시: ES만 compose로 올리고 `localhost:9200` 프로파일 사용 가능(문서화).

## API examples

```json
{"productId":"W1","productName":"[이벤트] 삼다수 2리터*6입","brand":"삼다수","category":"WATER"}
{"productId":"A1","productName":"삼성 비스포크 냉장고 RF85","brand":"삼성","category":"APPLIANCE","modelName":"RF85"}
{"productId":"F1","productName":"나이키 에어포스1 화이트 270","brand":"나이키","category":"FASHION","productCode":"AF1","color":"화이트","size":"270"}
{"productId":"FD1","productName":"오리온 초코파이 12입","brand":"오리온","category":"FOOD"}
{"productId":"B1","productName":"클린 코드","brand":"인사이트","category":"BOOK","isbn":"9788966260959","author":"로버트 C. 마틴"}
```

미지원/누락 `category` → HTTP 400.

## Testing

- Unit: Normalizer, 카테고리별 Strategy (key/standardName/searchText)
- Unit: Matcher with mocked `ElasticsearchCandidateSearch`
- Manual: README curl 시나리오 5카테고리 (compose up 후)

## README updates

- compose 기동/종료
- 카테고리 enum과 필드 가이드
- 5카테고리 ingest 예시
- catalogs / reviews 확인

## Risks / notes

- H2는 앱 재시작 시 초기화되므로 ES 인덱스도 앱 기동 시 재동기화 또는 빈 인덱스로 시작. 샘플은 **기동 시 인덱스 ensure + 런타임 upsert**로 충분. H2 데이터와 ES 불일치는 compose down/up 시 둘 다 초기화되면 해소.
- Spring Boot 4.1.0 의존성: Elasticsearch client 버전을 Boot BOM에 맞춤.
