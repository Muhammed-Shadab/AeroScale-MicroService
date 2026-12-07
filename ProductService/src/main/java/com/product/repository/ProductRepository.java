package com.product.repository;

import com.product.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProductRepository extends JpaRepository<Product, UUID> , JpaSpecificationExecutor<Product> {

    Optional<Product> findByIdAndSellerId(UUID id, UUID sellerId);

    @Query("""
        SELECT p FROM Product p
        WHERE p.sellerId = :sellerId
        AND (:status IS NULL OR p.status = :status)
        """)
    Page<Product> findAllBySellerId(UUID sellerId, Pageable pageable,Product.ProductStatus status);

    Page<Product> findByStatus(Product.ProductStatus status, Pageable pageable);

    boolean existsByIdAndSellerId(UUID id, UUID sellerId);


    @Query("""
        SELECT p FROM Product p
        WHERE p.status = :status
        """)
    Page<Product> findProductsByStatus(Pageable pageable, Product.ProductStatus status);

    @Query("""
        SELECT COUNT(*) FROM Product p
        WHERE p.status = :status
    """)
    int countProductsByStatus(Product.ProductStatus status);

    @Query("""
        SELECT p FROM Product p
        WHERE p.startTime >= :now
        AND p.startTime <= :to
        AND p.status = :status
    """)
    List<Product> getAllProductsWithStartTimeInThisDuration(Instant now, Instant to, Product.ProductStatus status);
}
