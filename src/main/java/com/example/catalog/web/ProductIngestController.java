package com.example.catalog.web;

import com.example.catalog.service.CatalogPipelineService;
import com.example.catalog.web.dto.PipelineResultResponse;
import com.example.catalog.web.dto.ProductIngestRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 상품 유입(ingest) API.
 * <p>
 * 운영에서는 Kafka Consumer가 같은 서비스 메서드를 호출하고,
 * 로컬/샘플 환경에서는 이 REST 엔드포인트로 이벤트를 시뮬레이션한다.
 */
@RestController
@RequestMapping("/api/products")
public class ProductIngestController {

    /** 카탈로그 매칭 파이프라인 오케스트레이션 서비스 */
    private final CatalogPipelineService pipelineService;

    public ProductIngestController(CatalogPipelineService pipelineService) {
        this.pipelineService = pipelineService;
    }

    /**
     * 상품 1건을 파이프라인에 투입한다.
     * <p>
     * Kafka 이벤트 수신을 REST로 시뮬레이션.
     * 실제 운영에서는 {@code @KafkaListener}가 같은 {@code service.ingest()}를 호출하면 된다.
     *
     * @param request 유입 상품 정보
     * @return 매칭/생성/검수대기 결과
     */
    @PostMapping("/ingest")
    public PipelineResultResponse ingest(@Valid @RequestBody ProductIngestRequest request) {
        return pipelineService.ingest(request);
    }
}
