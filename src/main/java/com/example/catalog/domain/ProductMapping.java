package com.example.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "product_mappings")
public class ProductMapping {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String productId;

    @Column(nullable = false)
    private String rawProductName;

    private Long catalogId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MatchStatus status;

    private Double score;

    @Column(length = 1000)
    private String reason;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected ProductMapping() {
    }

    public ProductMapping(String productId, String rawProductName, Long catalogId,
                          MatchStatus status, Double score, String reason) {
        this.productId = productId;
        this.rawProductName = rawProductName;
        this.catalogId = catalogId;
        this.status = status;
        this.score = score;
        this.reason = reason;
    }

    public Long getId() {
        return id;
    }

    public String getProductId() {
        return productId;
    }

    public String getRawProductName() {
        return rawProductName;
    }

    public Long getCatalogId() {
        return catalogId;
    }

    public MatchStatus getStatus() {
        return status;
    }

    public Double getScore() {
        return score;
    }

    public String getReason() {
        return reason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void confirm(Long catalogId, String reason) {
        this.catalogId = catalogId;
        this.status = MatchStatus.MATCHED;
        this.reason = reason;
        this.score = 1.0;
    }
}
