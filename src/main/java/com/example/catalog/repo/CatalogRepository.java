package com.example.catalog.repo;

import com.example.catalog.domain.Catalog;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogRepository extends JpaRepository<Catalog, Long> {
    Optional<Catalog> findByCatalogKey(String catalogKey);

    List<Catalog> findByBrandIgnoreCase(String brand);
}
