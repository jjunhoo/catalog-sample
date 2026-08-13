package com.example.catalog.repo;

import com.example.catalog.domain.MatchStatus;
import com.example.catalog.domain.ProductMapping;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductMappingRepository extends JpaRepository<ProductMapping, Long> {
    Optional<ProductMapping> findByProductId(String productId);

    List<ProductMapping> findByStatus(MatchStatus status);

    List<ProductMapping> findByCatalogId(Long catalogId);
}
