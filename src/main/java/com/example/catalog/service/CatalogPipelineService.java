package com.example.catalog.service;

import com.example.catalog.domain.Catalog;
import com.example.catalog.domain.ExtractedAttributes;
import com.example.catalog.domain.MatchStatus;
import com.example.catalog.domain.ProductMapping;
import com.example.catalog.pipeline.CategoryAttributeExtractor;
import com.example.catalog.pipeline.CatalogMatcher;
import com.example.catalog.pipeline.CatalogMatcher.MatchCandidate;
import com.example.catalog.pipeline.ProductNormalizer;
import com.example.catalog.repo.CatalogRepository;
import com.example.catalog.repo.ProductMappingRepository;
import com.example.catalog.search.CatalogIndexService;
import com.example.catalog.web.dto.PipelineResultResponse;
import com.example.catalog.web.dto.ProductIngestRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * 상품 → 표준 카탈로그 파이프라인 오케스트레이션 서비스.
 * <p>
 * Kafka Consumer 대신 REST로 들어온 상품을 같은 파이프라인으로 처리한다.
 * <pre>
 * 흐름: 정규화 → 속성추출 → 매칭 → 매핑/생성/검수대기 → 저장
 * </pre>
 * 매칭 점수는 {@code auto-threshold} / {@code review-threshold}로 분기한다.
 * <ul>
 *   <li>auto 이상 → MATCHED (기존 카탈로그 자동 매칭)</li>
 *   <li>review 미만 또는 후보 없음 → CREATED (신규 카탈로그 생성)</li>
 *   <li>그 사이 → NEEDS_REVIEW (수동 검수)</li>
 * </ul>
 */
@Service
public class CatalogPipelineService {

    private static final Logger log = LoggerFactory.getLogger(CatalogPipelineService.class);

    /** 상품명 정규화기 */
    private final ProductNormalizer normalizer;
    
    /** 카테고리별 속성 추출기 */
    private final CategoryAttributeExtractor extractor;
    
    /** 기존 카탈로그 후보 매칭기 */
    private final CatalogMatcher matcher;
    private final CatalogIndexService catalogIndexService;
    private final CatalogRepository catalogRepository;
    private final ProductMappingRepository mappingRepository;
    private final ObjectMapper objectMapper;
    
    /** 이 점수 이상이면 자동 MATCHED */
    private final double autoThreshold;
    
    /** 이 점수 미만이면 신규 CREATED (사이 구간은 NEEDS_REVIEW) */
    private final double reviewThreshold;

    public CatalogPipelineService(
            ProductNormalizer normalizer,
            CategoryAttributeExtractor extractor,
            CatalogMatcher matcher,
            CatalogIndexService catalogIndexService,
            CatalogRepository catalogRepository,
            ProductMappingRepository mappingRepository,
            ObjectMapper objectMapper,
            @Value("${catalog.match.auto-threshold}") double autoThreshold,
            @Value("${catalog.match.review-threshold}") double reviewThreshold
    ) {
        this.normalizer = normalizer;
        this.extractor = extractor;
        this.matcher = matcher;
        this.catalogIndexService = catalogIndexService;
        this.catalogRepository = catalogRepository;
        this.mappingRepository = mappingRepository;
        this.objectMapper = objectMapper;
        this.autoThreshold = autoThreshold;
        this.reviewThreshold = reviewThreshold;
    }

    /**
     * 상품 1건을 파이프라인에 넣어 매칭/생성/검수대기 결과를 반환한다.
     * <p>
     * 동일 {@code productId}가 이미 있으면 기존 매핑을 삭제한 뒤 재처리한다(재ingest 가정).
     *
     * @param request 유입 상품
     * @return 파이프라인 처리 결과
     */
    @Transactional
    public PipelineResultResponse ingest(ProductIngestRequest request) {
        // 동일 상품 재유입 시 이전 매핑을 덮어쓴다
        mappingRepository.findByProductId(request.productId()).ifPresent(mappingRepository::delete);

        String normalized = normalizer.normalize(request.productName());
        ExtractedAttributes attrs = extractor.extract(request.category(), normalized, request.brand(), request.hints());
        String attrsJson = toJson(attrs.attrs());
        log.info("normalized='{}' attrs={}", normalized, attrs);

        var best = matcher.findBestMatch(attrs, extractor.strategy(attrs.category()));

        MatchStatus status;
        Long catalogId;
        String catalogKey;
        String standardName;
        Double score;
        String reason;
        Catalog indexedCatalog = null;

        if (best.isPresent() && best.get().score() >= autoThreshold) {
            // 자동 매칭
            MatchCandidate candidate = best.get();
            Catalog catalog = candidate.catalog();
            status = MatchStatus.MATCHED;
            catalogId = catalog.getId();
            catalogKey = catalog.getCatalogKey();
            standardName = catalog.getStandardName();
            score = candidate.score();
            reason = candidate.reason();
            indexedCatalog = catalog;
        } else if (best.isEmpty() || best.get().score() < reviewThreshold) {
            // 후보 없거나 너무 낮으면 신규 생성
            Catalog created = catalogRepository.save(new Catalog(
                    attrs.catalogKey(),
                    attrs.standardName(),
                    attrs.brand(),
                    attrs.volume(),
                    attrs.volumeUnit(),
                    attrs.quantity(),
                    attrs.category().name(),
                    attrsJson,
                    attrs.searchText()
            ));
            status = MatchStatus.CREATED;
            catalogId = created.getId();
            catalogKey = created.getCatalogKey();
            standardName = created.getStandardName();
            score = best.map(candidate -> candidate.score()).orElse(0.0);
            reason = best.isEmpty() ? "no candidate, create new catalog" : "low score, create new catalog";
            indexedCatalog = created;
        } else {
            // 애매하면 검수 대기 (카탈로그는 아직 확정하지 않음)
            MatchCandidate candidate = best.get();
            status = MatchStatus.NEEDS_REVIEW;
            catalogId = candidate.catalog().getId();
            catalogKey = candidate.catalog().getCatalogKey();
            standardName = candidate.catalog().getStandardName();
            score = candidate.score();
            reason = "ambiguous score, needs human review";
        }

        ProductMapping mapping = mappingRepository.save(new ProductMapping(
                request.productId(),
                request.productName(),
                catalogId,
                status,
                score,
                reason
        ));

        if (status == MatchStatus.MATCHED || status == MatchStatus.CREATED) {
            catalogIndexService.upsert(indexedCatalog, attrs);
        }

        return new PipelineResultResponse(
                mapping.getProductId(),
                mapping.getStatus(),
                mapping.getScore(),
                mapping.getReason(),
                catalogId,
                catalogKey,
                standardName,
                attrs.category().name(),
                attrs.searchText(),
                attrsJson,
                normalized,
                attrs.brand(),
                attrs.volume() == null ? null : attrs.volume() + attrs.volumeUnit(),
                attrs.quantity()
        );
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            log.warn("Failed to serialize attrs to JSON. value={}", value, exception);
            return "{}";
        }
    }
}
