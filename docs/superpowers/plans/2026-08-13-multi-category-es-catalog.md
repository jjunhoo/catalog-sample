# Multi-Category ES Catalog Matching Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 생수/가전/패션/식품/도서 카테고리별 Strategy + Elasticsearch BM25 후보검색 + Docker Compose(앱·ES 동시 라이프사이클)로 카탈로그 파이프라인을 확장한다.

**Architecture:** 공통 Normalizer → 카테고리 Strategy로 속성/키 추출 → DB exact key 또는 ES BM25 후보 → Strategy rescore → 기존 auto/review 임계값으로 MATCHED/CREATED/NEEDS_REVIEW. 카탈로그 저장 시 ES upsert. `docker compose up/down`으로 앱과 ES를 함께 기동·종료.

**Tech Stack:** Java 17, Spring Boot 4.1.0, Spring Data JPA, H2, Elasticsearch Java API Client, Docker Compose

**Spec:** `docs/superpowers/specs/2026-08-13-multi-category-es-catalog-design.md`

## Global Constraints

- 벡터/임베딩 없음 — BM25 + category filter만
- category는 ingest 요청 필수 (`WATER|APPLIANCE|FASHION|FOOD|BOOK`)
- ES 장애 시 앱 종료 금지 — 로그 후 후보 없음 처리
- H2 유지 (외부 RDB 없음)
- 커밋은 사용자 요청 시에만 (플랜 Step의 commit은 건너뛰거나 사용자 확인 후)

## File Structure

| Path | Responsibility |
|------|----------------|
| `domain/ProductCategory.java` | 카테고리 enum |
| `domain/ExtractedAttributes.java` | 추출 결과 (attrs map + searchText) |
| `domain/Catalog.java` | attrsJson, searchText 추가 |
| `domain/CatalogDocument.java` | ES 문서 DTO (record) |
| `pipeline/category/CategoryStrategy.java` | 추출 + rescore 인터페이스 |
| `pipeline/category/*CategoryStrategy.java` | 5개 Strategy |
| `pipeline/CategoryAttributeExtractor.java` | Strategy 디스패치 (기존 AttributeExtractor 대체) |
| `search/ElasticsearchCandidateSearch.java` | ES BM25 검색 |
| `search/CatalogIndexService.java` | 인덱스 ensure + upsert |
| `config/ElasticsearchConfig.java` | ES client 빈 |
| `pipeline/CatalogMatcher.java` | exact → ES → rescore |
| `service/CatalogPipelineService.java` | 오케스트레이션 + 인덱싱 |
| `web/dto/ProductIngestRequest.java` | category 필수 + 선택 필드 |
| `web/dto/*Response.java` | 응답 필드 보강 |
| `Dockerfile`, `docker-compose.yml` | 앱+ES 라이프사이클 |
| `application.yml` | ES URI, 임계값 |

---

### Task 1: Domain foundation (ProductCategory + ExtractedAttributes + Catalog)

**Files:**
- Create: `src/main/java/com/example/catalog/domain/ProductCategory.java`
- Modify: `src/main/java/com/example/catalog/domain/ExtractedAttributes.java`
- Modify: `src/main/java/com/example/catalog/domain/Catalog.java`
- Test: `src/test/java/com/example/catalog/domain/ProductCategoryTest.java`

**Interfaces:**
- Produces: `ProductCategory` enum with `from(String)`; `ExtractedAttributes(ProductCategory category, String brand, String coreName, String catalogKey, String standardName, String searchText, Map<String,String> attrs)`; helpers `attr(String)`, `volume()`, `volumeUnit()`, `quantity()`; `Catalog` getters/setters for `attrsJson`, `searchText`

- [ ] **Step 1: Write failing test**

```java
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
```

- [ ] **Step 2: Run test — expect fail (class missing)**

Run: `./mvnw -q -Dtest=ProductCategoryTest test`  
Expected: compilation failure / class not found

- [ ] **Step 3: Implement domain types**

`ProductCategory.java`:
```java
package com.example.catalog.domain;

public enum ProductCategory {
    WATER, APPLIANCE, FASHION, FOOD, BOOK;

    public static ProductCategory from(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("category is required");
        }
        return ProductCategory.valueOf(raw.trim().toUpperCase());
    }
}
```

`ExtractedAttributes.java`:
```java
package com.example.catalog.domain;

import java.util.Map;

public record ExtractedAttributes(
        ProductCategory category,
        String brand,
        String coreName,
        String catalogKey,
        String standardName,
        String searchText,
        Map<String, String> attrs
) {
    public String attr(String key) {
        return attrs == null ? null : attrs.get(key);
    }

    public String volume() { return attr("volume"); }
    public String volumeUnit() { return attr("volumeUnit"); }
    public Integer quantity() {
        String q = attr("quantity");
        if (q == null || q.isBlank()) return 1;
        return Integer.parseInt(q);
    }
}
```

`Catalog.java` 변경 요지:
- 필드 추가: `attrsJson` (`@Column(length=4000)`), `searchText`
- 생성자 파라미터에 `attrsJson`, `searchText` 추가
- getter 추가
- category 값은 `"WATER"` 등 enum name 저장

- [ ] **Step 4: Run test — expect pass**

Run: `./mvnw -q -Dtest=ProductCategoryTest test`  
Expected: PASS

- [ ] **Step 5: Commit** (사용자 요청 시에만)

---

### Task 2: CategoryStrategy + WaterCategoryStrategy (기존 생수 로직 이전)

**Files:**
- Create: `src/main/java/com/example/catalog/pipeline/category/CategoryStrategy.java`
- Create: `src/main/java/com/example/catalog/pipeline/category/WaterCategoryStrategy.java`
- Create: `src/main/java/com/example/catalog/domain/CatalogDocument.java`
- Test: `src/test/java/com/example/catalog/pipeline/category/WaterCategoryStrategyTest.java`

**Interfaces:**
- Consumes: `ExtractedAttributes`, `ProductIngestRequest` (아직 확장 전이면 brand/category/productName만 사용; Task 5에서 필드 추가 — 지금은 Strategy에 `extract(String normalizedName, String brand, Map<String,String> hints)` 시그니처 사용)
- Produces:
```java
public interface CategoryStrategy {
    ProductCategory category();
    ExtractedAttributes extract(String normalizedName, String brand, Map<String, String> hints);
    double rescore(CatalogDocument candidate, ExtractedAttributes attrs);
}
```
```java
public record CatalogDocument(
    Long catalogId, String category, String catalogKey, String brand,
    String standardName, String searchText, Map<String, String> attrs
) {}
```

- [ ] **Step 1: Failing test — water extract key**

```java
@Test
void extract_samdasoo() {
    var s = new WaterCategoryStrategy();
    var attrs = s.extract("제주 삼다수 2lx6개", "삼다수", Map.of());
    assertEquals(ProductCategory.WATER, attrs.category());
    assertEquals("2", attrs.volume());
    assertEquals("L", attrs.volumeUnit());
    assertEquals(6, attrs.quantity());
    assertTrue(attrs.catalogKey().contains("삼다수"));
    assertFalse(attrs.searchText().isBlank());
}
```

- [ ] **Step 2: Run — expect fail**

- [ ] **Step 3: Implement WaterCategoryStrategy**

기존 `AttributeExtractor`의 VOLUME/QUANTITY/브랜드 로직을 이전.
- catalogKey: `brand|core|volume|volumeUnit|quantity` (소문자 brand)
- standardName: `삼다수 2L 6개` 형태
- searchText: standardName lower/정규화
- attrs map: volume, volumeUnit, quantity
- rescore: brand 0.4 + volume/unit 0.3 + quantity 0.15 + name 유사 0.15 (기존 CatalogMatcher.score와 동일)

- [ ] **Step 4: Tests pass**

- [ ] **Step 5: Commit** (요청 시)

---

### Task 3: Remaining four strategies

**Files:**
- Create: `.../ApplianceCategoryStrategy.java`
- Create: `.../FashionCategoryStrategy.java`
- Create: `.../FoodCategoryStrategy.java`
- Create: `.../BookCategoryStrategy.java`
- Test: `.../CategoryStrategiesTest.java`

**Interfaces:**
- Same `CategoryStrategy` as Task 2
- hints keys: `modelName`, `productCode`, `color`, `size`, `isbn`, `author`, `weight`, `flavor`

- [ ] **Step 1: Write tests**

```java
@Test void appliance_usesBrandAndModel() {
    var attrs = new ApplianceCategoryStrategy()
        .extract("삼성 비스포크 냉장고 rf85", "삼성", Map.of("modelName", "RF85"));
    assertEquals("삼성|rf85", attrs.catalogKey()); // brand|model lower
}

@Test void fashion_key() {
    var attrs = new FashionCategoryStrategy()
        .extract("나이키 에어포스1 화이트 270", "나이키",
            Map.of("productCode","AF1","color","화이트","size","270"));
    assertTrue(attrs.catalogKey().contains("af1"));
}

@Test void food_key() {
    var attrs = new FoodCategoryStrategy()
        .extract("오리온 초코파이 12개", "오리온", Map.of());
    assertEquals(ProductCategory.FOOD, attrs.category());
    assertNotNull(attrs.catalogKey());
}

@Test void book_prefersIsbn() {
    var attrs = new BookCategoryStrategy()
        .extract("클린 코드", "인사이트",
            Map.of("isbn","9788966260959","author","로버트 C. 마틴"));
    assertEquals("isbn|9788966260959", attrs.catalogKey());
}
```

- [ ] **Step 2: Run — fail**

- [ ] **Step 3: Implement four strategies**

| Strategy | catalogKey | rescore focus |
|----------|------------|---------------|
| APPLIANCE | `brand\|modelName` | model exact 0.5 + brand 0.4 + name 0.1 |
| FASHION | `brand\|productCode\|color\|size` | code 0.4 + color 0.2 + size 0.2 + brand 0.2 |
| FOOD | `brand\|core\|weightOrVol\|qty` | brand 0.4 + weight 0.2 + qty 0.2 + name 0.2 |
| BOOK | `isbn\|{isbn}` or `title\|author\|title` | isbn exact 1.0; else title+author |

modelName/isbn 없으면 normalizedName에서 간단 패턴/토큰 추출(샘플 수준).

- [ ] **Step 4: Tests pass**

- [ ] **Step 5: Commit** (요청 시)

---

### Task 4: CategoryAttributeExtractor + wire out old AttributeExtractor

**Files:**
- Create: `src/main/java/com/example/catalog/pipeline/CategoryAttributeExtractor.java`
- Delete or deprecate: `src/main/java/com/example/catalog/pipeline/AttributeExtractor.java`
- Modify: `CatalogPipelineService` to use new extractor (partial — full pipeline in Task 7)
- Test: `CategoryAttributeExtractorTest.java`

**Interfaces:**
```java
public ExtractedAttributes extract(ProductCategory category, String normalizedName,
                                   String brand, Map<String,String> hints);
public CategoryStrategy strategy(ProductCategory category);
```

- [ ] **Step 1: Test dispatch to WATER**
- [ ] **Step 2: Fail**
- [ ] **Step 3: Implement dispatcher `@Component` collecting `List<CategoryStrategy>` into EnumMap**
- [ ] **Step 4: Pass; remove old AttributeExtractor usages**
- [ ] **Step 5: Commit** (요청 시)

---

### Task 5: Request/Response DTO + validation

**Files:**
- Modify: `web/dto/ProductIngestRequest.java`
- Modify: `web/dto/PipelineResultResponse.java`
- Modify: `web/dto/CatalogResponse.java`
- Test: `@WebMvcTest` or validation unit test

**Interfaces:**
```java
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
  public Map<String,String> hints() { /* non-blank optional fields into map */ }
}
```

- [ ] **Step 1: Test missing category → 400 on `/api/products/ingest`**
- [ ] **Step 2: Fail / implement request + controller still compiles**
- [ ] **Step 3: hints() helper; CatalogResponse include category, searchText, attrsJson**
- [ ] **Step 4: Pass**
- [ ] **Step 5: Commit** (요청 시)

---

### Task 6: Elasticsearch client, search, index service

**Files:**
- Modify: `pom.xml` — add `co.elastic.clients:elasticsearch-java` and `elasticsearch-rest-client` (versions from Boot BOM if managed; else align with ES 8.x image)
- Create: `config/ElasticsearchConfig.java`
- Create: `search/ElasticsearchCandidateSearch.java`
- Create: `search/CatalogIndexService.java`
- Modify: `application.yml`
- Test: unit test with mocked ElasticsearchClient **or** pure logic test on query builder if client hard to mock — prefer interface:

```java
public interface CandidateSearch {
  List<CatalogDocument> search(ProductCategory category, String searchText, String brand, int size);
}
```
Implementation: `ElasticsearchCandidateSearch implements CandidateSearch`

- [ ] **Step 1: Add interface + fake in-memory impl for tests; write Matcher-facing test later**
- [ ] **Step 2: Add ES dependencies and config**

`application.yml`:
```yaml
catalog:
  match:
    auto-threshold: 0.85
    review-threshold: 0.60
  elasticsearch:
    index: catalogs
    candidate-size: 10

spring:
  elasticsearch:
    uris: ${SPRING_ELASTICSEARCH_URIS:http://localhost:9200}
```

`ElasticsearchConfig`: create `ElasticsearchClient` from uris.

`CatalogIndexService`:
- `@PostConstruct` or `ApplicationRunner`: create index if missing (mappings: category keyword, searchText text, brand text, catalogKey keyword, attrs object)
- `upsert(Catalog catalog, ExtractedAttributes attrs)` → index id = catalogId string

`ElasticsearchCandidateSearch`:
- bool filter term category
- multi_match on searchText, standardName, brand, catalogKey
- map hits → `CatalogDocument`
- catch Exception → log warn, return `List.of()`

- [ ] **Step 3: Unit test InMemoryCandidateSearch used by matcher tests**
- [ ] **Step 4: Compile `./mvnw -q -DskipTests compile`**
- [ ] **Step 5: Commit** (요청 시)

---

### Task 7: CatalogMatcher + PipelineService integration

**Files:**
- Modify: `pipeline/CatalogMatcher.java`
- Modify: `service/CatalogPipelineService.java`
- Modify: `repo/CatalogRepository.java` — add `findByCategory` if needed (optional)
- Test: `CatalogMatcherTest.java`, `CatalogPipelineServiceTest.java` (mock CandidateSearch + repos)

**Interfaces:**
- Consumes: `CategoryAttributeExtractor`, `CandidateSearch`, `CatalogIndexService`, thresholds
- Matcher:
```java
Optional<MatchCandidate> findBestMatch(ExtractedAttributes attrs, CategoryStrategy strategy);
```

- [ ] **Step 1: Matcher test — exact key wins; ES candidate rescored; ES empty → empty optional**
- [ ] **Step 2: Fail**
- [ ] **Step 3: Implement matcher flow + pipeline**

Pipeline `ingest`:
1. delete existing mapping by productId
2. normalize
3. `extractor.extract(request.category(), normalized, request.brand(), request.hints())`
4. `matcher.findBestMatch(attrs, extractor.strategy(attrs.category()))`
5. threshold branch (unchanged semantics)
6. on CREATED: save Catalog with attrsJson (ObjectMapper write attrs), searchText
7. save ProductMapping
8. if MATCHED or CREATED: `catalogIndexService.upsert(...)`
9. return PipelineResultResponse (include category, searchText)

NEEDS_REVIEW: do **not** require ES upsert of new catalog (catalog already exists as candidate — optional upsert skip)

- [ ] **Step 4: Tests pass; `./mvnw -q test`**
- [ ] **Step 5: Commit** (요청 시)

---

### Task 8: Docker Compose lifecycle + README

**Files:**
- Create: `Dockerfile`
- Create: `docker-compose.yml`
- Create: `.dockerignore`
- Modify: `README.md`
- Optional: `application-docker.yml` if needed

**Dockerfile (multi-stage):**
```dockerfile
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn -q -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/app.jar"]
```

**docker-compose.yml:**
```yaml
services:
  elasticsearch:
    image: docker.elastic.co/elasticsearch/elasticsearch:8.15.3
    environment:
      - discovery.type=single-node
      - xpack.security.enabled=false
      - ES_JAVA_OPTS=-Xms512m -Xmx512m
    ports:
      - "9200:9200"
    healthcheck:
      test: ["CMD-SHELL", "curl -s http://localhost:9200/_cluster/health | grep -vq '\"status\":\"red\"'"]
      interval: 10s
      timeout: 5s
      retries: 30

  app:
    build: .
    ports:
      - "8080:8080"
    environment:
      SPRING_ELASTICSEARCH_URIS: http://elasticsearch:9200
    depends_on:
      elasticsearch:
        condition: service_healthy
```

- [ ] **Step 1: Add Dockerfile, compose, .dockerignore**
- [ ] **Step 2: Update README — compose up/down, 5 category curl examples, local ES-only profile note**
- [ ] **Step 3: `docker compose up --build -d` then curl WATER ingest; expect 200**
- [ ] **Step 4: `docker compose down`**
- [ ] **Step 5: Commit** (요청 시)

---

## Spec coverage checklist

| Spec item | Task |
|-----------|------|
| Category enum + required category | 1, 5 |
| Category strategies ×5 | 2, 3 |
| CategoryAttributeExtractor | 4 |
| Catalog attrsJson/searchText | 1, 7 |
| ES BM25 + category filter | 6 |
| CatalogIndexService upsert + ensure index | 6, 7 |
| Matcher exact → ES → rescore | 7 |
| Thresholds MATCHED/CREATED/NEEDS_REVIEW | 7 |
| ES failure soft-fail | 6 |
| Docker compose app+ES lifecycle | 8 |
| README examples | 8 |
| No vectors | 6 (BM25 only) |

## Execution handoff

Plan complete and saved to `docs/superpowers/plans/2026-08-13-multi-category-es-catalog.md`.

**Two execution options:**

1. **Subagent-Driven (recommended)** — task마다 새 서브에이전트, 사이 리뷰
2. **Inline Execution** — 이 세션에서 순서대로 구현

Which approach?
