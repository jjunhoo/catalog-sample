package com.example.catalog.pipeline;

import com.example.catalog.domain.Catalog;
import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ExtractedAttributes;
import com.example.catalog.pipeline.category.CategoryStrategy;
import com.example.catalog.repo.CatalogRepository;
import com.example.catalog.search.CandidateSearch;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 파이프라인 3단계: 기존 카탈로그 매칭.
 * <pre>
 * 1단계 ProductNormalizer → 2단계 CategoryAttributeExtractor → 3단계 CatalogMatcher
 * </pre>
 * 매칭 순서:
 * <ol>
 *   <li>{@code catalogKey} 정확 일치 → 점수 1.0 즉시 반환</li>
 *   <li>ES {@link CandidateSearch}로 후보 {@link CatalogDocument} 조회</li>
 *   <li>각 후보를 {@link CategoryStrategy#rescore}로 재점수하여 최고 점수 선택</li>
 * </ol>
 * <p>
 * 점수 해석(서비스 임계값): ≥ auto → MATCHED, &lt; review → CREATED, 사이 → NEEDS_REVIEW.
 */
@Component
public class CatalogMatcher {

    private final CatalogRepository catalogRepository;
    private final CandidateSearch candidateSearch;
    private final int candidateSize;

    public CatalogMatcher(
            CatalogRepository catalogRepository,
            CandidateSearch candidateSearch,
            @Value("${catalog.elasticsearch.candidate-size:10}") int candidateSize
    ) {
        this.catalogRepository = catalogRepository;
        this.candidateSearch = candidateSearch;
        this.candidateSize = candidateSize;
    }

    /**
     * 최고 점수 매칭 후보를 반환한다.
     * catalogKey 완전 일치면 1.0, 그렇지 않으면 ES 후보 검색 후 {@code strategy.rescore} 최대값을 선택한다.
     *
     * @param attrs    2단계에서 추출한 속성
     * @param strategy 카테고리별 재점수 전략
     * @return 최고 후보 (없으면 empty)
     */
    public Optional<MatchCandidate> findBestMatch(ExtractedAttributes attrs, CategoryStrategy strategy) {
        Optional<Catalog> exact = catalogRepository.findByCatalogKey(attrs.catalogKey());
        if (exact.isPresent()) {
            return Optional.of(new MatchCandidate(exact.get(), 1.0, "catalogKey exact match"));
        }

        if (attrs.category() == null) {
            return Optional.empty();
        }

        List<CatalogDocument> candidates = candidateSearch.search(
                attrs.category(),
                attrs.searchText(),
                attrs.brand(),
                candidateSize
        );
        MatchCandidate bestCandidate = null;
        for (CatalogDocument candidate : candidates) {
            Optional<MatchCandidate> maybeCandidate = toMatchCandidate(candidate, attrs, strategy);
            if (maybeCandidate.isEmpty()) {
                continue;
            }
            MatchCandidate resolved = maybeCandidate.get();
            if (bestCandidate == null || resolved.score() > bestCandidate.score()) {
                bestCandidate = resolved;
            }
        }
        return Optional.ofNullable(bestCandidate);
    }

    private Optional<MatchCandidate> toMatchCandidate(
            CatalogDocument candidate,
            ExtractedAttributes attrs,
            CategoryStrategy strategy
    ) {
        if (candidate == null || candidate.catalogId() == null) {
            return Optional.empty();
        }

        return catalogRepository.findById(candidate.catalogId())
                .map(catalog -> new MatchCandidate(
                        catalog,
                        strategy.rescore(candidate, attrs),
                        "candidate rescored from search"
                ));
    }

    public record MatchCandidate(Catalog catalog, double score, String reason) {
    }
}
