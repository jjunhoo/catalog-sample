package com.example.catalog.search;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import com.example.catalog.domain.Catalog;
import com.example.catalog.domain.CatalogDocument;
import com.example.catalog.domain.ExtractedAttributes;
import java.io.IOException;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;

@Service
public class CatalogIndexService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogIndexService.class);

    private final ElasticsearchClient elasticsearchClient;
    private final String indexName;

    public CatalogIndexService(
            ElasticsearchClient elasticsearchClient,
            @Value("${catalog.elasticsearch.index:catalogs}") String indexName
    ) {
        this.elasticsearchClient = elasticsearchClient;
        this.indexName = indexName;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensureIndex();
        } catch (Exception exception) {
            log.warn("Failed to ensure Elasticsearch index '{}'. App continues without ES.", indexName, exception);
        }
    }

    public void ensureIndex() throws IOException {
        boolean exists = elasticsearchClient.indices()
                .exists(request -> request.index(indexName))
                .value();
        if (exists) {
            return;
        }

        elasticsearchClient.indices().create(request -> request
                .index(indexName)
                .mappings(mapping -> mapping
                        .properties("catalogId", property -> property.long_(value -> value))
                        .properties("category", property -> property.keyword(value -> value))
                        .properties("catalogKey", property -> property.keyword(value -> value))
                        .properties("brand", property -> property.text(value -> value))
                        .properties("standardName", property -> property.text(value -> value))
                        .properties("searchText", property -> property.text(value -> value))
                        .properties("attrs", property -> property.object(value -> value))
                ));

        log.info("Created Elasticsearch index '{}'", indexName);
    }

    public void upsert(Catalog catalog, ExtractedAttributes attrs) {
        if (catalog == null || catalog.getId() == null) {
            log.warn("Skip indexing because catalog/id is null. catalog={}", catalog);
            return;
        }

        Map<String, String> attrMap = attrs == null ? Map.of() : attrs.attrs();
        String category = catalog.getCategory() == null && attrs != null && attrs.category() != null
                ? attrs.category().name()
                : catalog.getCategory();
        String searchText = catalog.getSearchText() == null && attrs != null ? attrs.searchText() : catalog.getSearchText();

        CatalogDocument document = new CatalogDocument(
                catalog.getId(),
                category,
                catalog.getCatalogKey(),
                catalog.getBrand(),
                catalog.getStandardName(),
                searchText,
                attrMap
        );

        try {
            elasticsearchClient.index(request -> request
                    .index(indexName)
                    .id(String.valueOf(catalog.getId()))
                    .document(document));
        } catch (Exception exception) {
            log.warn("Failed to upsert catalog document to index '{}'. catalogId={}", indexName, catalog.getId(), exception);
        }
    }
}
