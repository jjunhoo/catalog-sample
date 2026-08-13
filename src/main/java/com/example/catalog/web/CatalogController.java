package com.example.catalog.web;

import com.example.catalog.domain.MatchStatus;
import com.example.catalog.domain.ProductMapping;
import com.example.catalog.repo.CatalogRepository;
import com.example.catalog.repo.ProductMappingRepository;
import com.example.catalog.web.dto.CatalogResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 표준 카탈로그 조회·검수 API.
 * <p>
 * 파이프라인 결과로 생성된 카탈로그/매핑을 조회하고,
 * NEEDS_REVIEW 상태를 수동 확정할 때 사용한다.
 */
@RestController
@RequestMapping("/api/catalogs")
public class CatalogController {

    /** 표준 카탈로그 저장소 */
    private final CatalogRepository catalogRepository;
    /** 상품 ↔ 카탈로그 매핑 저장소 */
    private final ProductMappingRepository mappingRepository;

    public CatalogController(CatalogRepository catalogRepository,
                             ProductMappingRepository mappingRepository) {
        this.catalogRepository = catalogRepository;
        this.mappingRepository = mappingRepository;
    }

    /**
     * 전체 카탈로그 목록 조회.
     *
     * @return 카탈로그 응답 DTO 목록
     */
    @GetMapping
    public List<CatalogResponse> list() {
        return catalogRepository.findAll().stream()
                .map(CatalogResponse::from)
                .toList();
    }

    /**
     * 카탈로그 상세 + 해당 카탈로그에 매핑된 상품 목록 조회.
     *
     * @param id 카탈로그 ID
     * @return catalog, mappings 키를 가진 응답 맵
     */
    @GetMapping("/{id}")
    public Map<String, Object> detail(@PathVariable Long id) {
        var catalog = catalogRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "catalog not found"));

        List<ProductMapping> mappings = mappingRepository.findByCatalogId(id);

        Map<String, Object> body = new HashMap<>();
        body.put("catalog", CatalogResponse.from(catalog));
        body.put("mappings", mappings);
        return body;
    }

    /**
     * 검수 대기(NEEDS_REVIEW) 매핑 목록 조회.
     *
     * @return 수동 확인이 필요한 상품 매핑 목록
     */
    @GetMapping("/reviews")
    public List<ProductMapping> reviews() {
        return mappingRepository.findByStatus(MatchStatus.NEEDS_REVIEW);
    }

    /**
     * 검수 대기 상품을 특정 카탈로그로 확정(MATCHED) 처리.
     *
     * @param productId 상품 ID
     * @param catalogId 확정할 카탈로그 ID
     * @return 확정된 매핑 엔티티
     */
    @PostMapping("/reviews/{productId}/confirm/{catalogId}")
    public ProductMapping confirm(@PathVariable String productId, @PathVariable Long catalogId) {
        if (!catalogRepository.existsById(catalogId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "catalog not found");
        }
        ProductMapping mapping = mappingRepository.findByProductId(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "mapping not found"));
        mapping.confirm(catalogId, "confirmed by reviewer");
        return mappingRepository.save(mapping);
    }
}
