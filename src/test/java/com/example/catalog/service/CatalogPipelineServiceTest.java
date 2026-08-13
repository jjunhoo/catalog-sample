package com.example.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.catalog.domain.Catalog;
import com.example.catalog.domain.ExtractedAttributes;
import com.example.catalog.domain.MatchStatus;
import com.example.catalog.domain.ProductCategory;
import com.example.catalog.domain.ProductMapping;
import com.example.catalog.pipeline.CatalogMatcher;
import com.example.catalog.pipeline.CatalogMatcher.MatchCandidate;
import com.example.catalog.pipeline.CategoryAttributeExtractor;
import com.example.catalog.pipeline.ProductNormalizer;
import com.example.catalog.pipeline.category.CategoryStrategy;
import com.example.catalog.repo.CatalogRepository;
import com.example.catalog.repo.ProductMappingRepository;
import com.example.catalog.search.CatalogIndexService;
import com.example.catalog.web.dto.PipelineResultResponse;
import com.example.catalog.web.dto.ProductIngestRequest;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class CatalogPipelineServiceTest {

    @Mock
    private ProductNormalizer normalizer;

    @Mock
    private CategoryAttributeExtractor extractor;

    @Mock
    private CatalogMatcher matcher;

    @Mock
    private CatalogIndexService catalogIndexService;

    @Mock
    private CatalogRepository catalogRepository;

    @Mock
    private ProductMappingRepository mappingRepository;

    @Mock
    private CategoryStrategy strategy;

    private CatalogPipelineService service;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        service = new CatalogPipelineService(
                normalizer,
                extractor,
                matcher,
                catalogIndexService,
                catalogRepository,
                mappingRepository,
                objectMapper,
                0.85,
                0.60
        );
        when(mappingRepository.findByProductId(any())).thenReturn(Optional.empty());
        when(mappingRepository.save(any(ProductMapping.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void ingest_created_savesCatalogAndUpsertsIndex() throws Exception {
        ProductIngestRequest request = request();
        ExtractedAttributes attrs = attrs();
        when(normalizer.normalize(request.productName())).thenReturn("정규화상품명");
        when(extractor.extract(request.category(), "정규화상품명", request.brand(), request.hints()))
                .thenReturn(attrs);
        when(extractor.strategy(attrs.category())).thenReturn(strategy);
        when(matcher.findBestMatch(attrs, strategy)).thenReturn(Optional.empty());
        when(catalogRepository.save(any(Catalog.class))).thenAnswer(invocation -> {
            Catalog saved = invocation.getArgument(0);
            setId(saved, 101L);
            return saved;
        });

        PipelineResultResponse response = service.ingest(request);

        ArgumentCaptor<Catalog> catalogCaptor = ArgumentCaptor.forClass(Catalog.class);
        verify(catalogRepository).save(catalogCaptor.capture());
        Catalog savedCatalog = catalogCaptor.getValue();
        assertEquals(attrs.searchText(), savedCatalog.getSearchText());
        assertEquals(attrs.volume(), savedCatalog.getVolume());
        assertEquals(attrs.volumeUnit(), savedCatalog.getVolumeUnit());
        assertEquals(attrs.quantity(), savedCatalog.getQuantity());
        assertEquals(objectMapper.writeValueAsString(attrs.attrs()), savedCatalog.getAttrsJson());
        verify(matcher).findBestMatch(attrs, strategy);
        verify(catalogIndexService).upsert(savedCatalog, attrs);
        assertEquals(MatchStatus.CREATED, response.status());
    }

    @Test
    void ingest_matched_upsertsExistingCatalog() {
        ProductIngestRequest request = request();
        ExtractedAttributes attrs = attrs();
        Catalog existing = catalog(11L, "water|11", "브랜드 워터 2L 6개");

        when(normalizer.normalize(request.productName())).thenReturn("정규화상품명");
        when(extractor.extract(request.category(), "정규화상품명", request.brand(), request.hints()))
                .thenReturn(attrs);
        when(extractor.strategy(attrs.category())).thenReturn(strategy);
        when(matcher.findBestMatch(attrs, strategy))
                .thenReturn(Optional.of(new MatchCandidate(existing, 0.90, "good candidate")));

        PipelineResultResponse response = service.ingest(request);

        verify(catalogRepository, never()).save(any(Catalog.class));
        verify(catalogIndexService).upsert(existing, attrs);
        assertEquals(MatchStatus.MATCHED, response.status());
    }

    @Test
    void ingest_needsReview_doesNotCreateOrUpsert() {
        ProductIngestRequest request = request();
        ExtractedAttributes attrs = attrs();
        Catalog existing = catalog(12L, "water|12", "브랜드 워터 2L 6개");

        when(normalizer.normalize(request.productName())).thenReturn("정규화상품명");
        when(extractor.extract(request.category(), "정규화상품명", request.brand(), request.hints()))
                .thenReturn(attrs);
        when(extractor.strategy(attrs.category())).thenReturn(strategy);
        when(matcher.findBestMatch(attrs, strategy))
                .thenReturn(Optional.of(new MatchCandidate(existing, 0.70, "ambiguous")));

        PipelineResultResponse response = service.ingest(request);

        verify(catalogRepository, never()).save(any(Catalog.class));
        verify(catalogIndexService, never()).upsert(any(Catalog.class), any(ExtractedAttributes.class));
        assertEquals(MatchStatus.NEEDS_REVIEW, response.status());
    }

    private ProductIngestRequest request() {
        return new ProductIngestRequest(
                "P-100",
                "브랜드 워터 2L x 6개",
                ProductCategory.WATER,
                "브랜드",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    private ExtractedAttributes attrs() {
        return new ExtractedAttributes(
                ProductCategory.WATER,
                "브랜드",
                "워터",
                "brand|water|2|L|6",
                "브랜드 워터 2L 6개",
                "브랜드 워터 2l 6",
                Map.of("volume", "2", "volumeUnit", "L", "quantity", "6")
        );
    }

    private Catalog catalog(Long id, String key, String standardName) {
        Catalog catalog = new Catalog(key, standardName, "브랜드", "2", "L", 6, "WATER", "{}", "브랜드 워터");
        setId(catalog, id);
        return catalog;
    }

    private void setId(Catalog catalog, Long id) {
        try {
            Field field = Catalog.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(catalog, id);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Failed to set catalog id in test", exception);
        }
    }
}
