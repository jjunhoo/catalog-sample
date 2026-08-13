package com.example.catalog.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.query_dsl.TextQueryType;
import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ProductCategory;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ElasticsearchCandidateSearch implements CandidateSearch {

    private static final Logger log = LoggerFactory.getLogger(ElasticsearchCandidateSearch.class);

    private final ElasticsearchClient elasticsearchClient;
    private final String indexName;
    private final int defaultCandidateSize;

    public ElasticsearchCandidateSearch(
            ElasticsearchClient elasticsearchClient,
            @Value("${catalog.elasticsearch.index:catalogs}") String indexName,
            @Value("${catalog.elasticsearch.candidate-size:10}") int defaultCandidateSize
    ) {
        this.elasticsearchClient = elasticsearchClient;
        this.indexName = indexName;
        this.defaultCandidateSize = defaultCandidateSize;
    }

    @Override
    public List<CatalogDocument> search(ProductCategory category, String searchText, String brand, int size) {
        int candidateSize = size > 0 ? size : defaultCandidateSize;
        try {
            var response = elasticsearchClient.search(search -> search
                            .index(indexName)
                            .size(candidateSize)
                            .query(query -> query.bool(bool -> {
                                bool.filter(filter -> filter.term(term -> term
                                        .field("category")
                                        .value(category.name())));

                                if (searchText == null || searchText.isBlank()) {
                                    bool.must(must -> must.matchAll(matchAll -> matchAll));
                                } else {
                                    bool.must(must -> must.multiMatch(multiMatch -> multiMatch
                                            .query(searchText)
                                            .fields("searchText^3", "standardName^2", "brand", "catalogKey")
                                            .type(TextQueryType.BestFields)));
                                }
                                return bool;
                            })),
                    CatalogDocument.class
            );

            return response.hits().hits().stream()
                    .map(hit -> hit.source())
                    .filter(Objects::nonNull)
                    .toList();
        } catch (Exception exception) {
            log.warn("Elasticsearch candidate search failed. category={} searchText='{}' brand='{}'",
                    category, searchText, brand, exception);
            return List.of();
        }
    }
}
