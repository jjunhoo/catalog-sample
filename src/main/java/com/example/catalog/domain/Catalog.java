package com.example.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "catalogs")
public class Catalog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String catalogKey;

    @Column(nullable = false)
    private String standardName;

    private String brand;
    private String volume;
    private String volumeUnit;
    private Integer quantity;
    private String category;

    @Column(length = 4000)
    private String attrsJson;

    private String searchText;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected Catalog() {
    }

    public Catalog(String catalogKey, String standardName, String brand, String volume,
                   String volumeUnit, Integer quantity, String category,
                   String attrsJson, String searchText) {
        this.catalogKey = catalogKey;
        this.standardName = standardName;
        this.brand = brand;
        this.volume = volume;
        this.volumeUnit = volumeUnit;
        this.quantity = quantity;
        this.category = category;
        this.attrsJson = attrsJson;
        this.searchText = searchText;
    }

    public Long getId() {
        return id;
    }

    public String getCatalogKey() {
        return catalogKey;
    }

    public String getStandardName() {
        return standardName;
    }

    public String getBrand() {
        return brand;
    }

    public String getVolume() {
        return volume;
    }

    public String getVolumeUnit() {
        return volumeUnit;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public String getCategory() {
        return category;
    }

    public String getAttrsJson() {
        return attrsJson;
    }

    public void setAttrsJson(String attrsJson) {
        this.attrsJson = attrsJson;
    }

    public String getSearchText() {
        return searchText;
    }

    public void setSearchText(String searchText) {
        this.searchText = searchText;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
