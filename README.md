# catalog-sample

Java + Spring Boot 기반의 표준상품 카탈로그 파이프라인 샘플입니다.

```text
상품 ingest (REST)
  → 정규화
  → 속성 추출
  → 기존 카탈로그 매칭
  → MATCHED / CREATED / NEEDS_REVIEW
  → H2 저장
```

운영 환경에서는 동일한 `CatalogPipelineService`를 Kafka Consumer에서 호출하면 됩니다.

## Docker Compose 실행

```bash
docker compose up --build
```

- 앱: `http://localhost:8080`
- Elasticsearch: `http://localhost:9200`

백그라운드 실행:

```bash
docker compose up --build -d
```

## ES only + local app

```bash
docker compose up elasticsearch -d
export JAVA_HOME=$(/usr/libexec/java_home -v 17)
./mvnw spring-boot:run
# uses localhost:9200
```

중지/정리:

```bash
docker compose down
```

## 카테고리 enum

`POST /api/products/ingest`의 `category`는 필수이며 아래 값만 허용됩니다.

- `WATER`
- `APPLIANCE`
- `FASHION`
- `FOOD`
- `BOOK`

## API 예시 (카테고리별 ingest 5건)

### 1) WATER

```bash
curl -s -X POST http://localhost:8080/api/products/ingest \
  -H 'Content-Type: application/json' \
  -d '{
    "productId": "W-001",
    "productName": "제주 삼다수 2L 6개",
    "category": "WATER",
    "brand": "삼다수"
  }' | jq
```

### 2) APPLIANCE

```bash
curl -s -X POST http://localhost:8080/api/products/ingest \
  -H 'Content-Type: application/json' \
  -d '{
    "productId": "A-001",
    "productName": "LG 코드제로 A9S 무선청소기",
    "category": "APPLIANCE",
    "brand": "LG",
    "modelName": "A9S"
  }' | jq
```

### 3) FASHION

```bash
curl -s -X POST http://localhost:8080/api/products/ingest \
  -H 'Content-Type: application/json' \
  -d '{
    "productId": "F-001",
    "productName": "나이키 에어맥스 270 블랙 275",
    "category": "FASHION",
    "brand": "NIKE",
    "size": "275"
  }' | jq
```

### 4) FOOD

```bash
curl -s -X POST http://localhost:8080/api/products/ingest \
  -H 'Content-Type: application/json' \
  -d '{
    "productId": "FO-001",
    "productName": "오리온 초코파이 12입",
    "category": "FOOD",
    "brand": "오리온",
    "flavor": "초코"
  }' | jq
```

### 5) BOOK

```bash
curl -s -X POST http://localhost:8080/api/products/ingest \
  -H 'Content-Type: application/json' \
  -d '{
    "productId": "B-001",
    "productName": "클린 코드",
    "category": "BOOK",
    "author": "Robert C. Martin",
    "isbn": "9788966260959"
  }' | jq
```

## 조회/검수 엔드포인트

카탈로그 목록:

```bash
curl -s http://localhost:8080/api/catalogs | jq
```

카탈로그 상세:

```bash
curl -s http://localhost:8080/api/catalogs/{id} | jq
```

검수 대기 목록:

```bash
curl -s http://localhost:8080/api/catalogs/reviews | jq
```

검수 확정:

```bash
curl -s -X POST http://localhost:8080/api/catalogs/reviews/{productId}/confirm/{catalogId} | jq
```

## 로컬 Elasticsearch 전용 참고

- 이 Compose 구성은 로컬 개발용입니다.
- Elasticsearch 보안(`xpack.security.enabled=false`)을 비활성화한 상태이므로 운영 환경에서 사용하면 안 됩니다.
- 앱은 `SPRING_ELASTICSEARCH_URIS` 환경 변수로 ES 주소를 주입받습니다.
