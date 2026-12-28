package com.product.service;


import com.product.Client.InventoryClient;
import com.product.cache.ProductCache;
import com.product.dto.request.CatalogQuery;
import com.product.dto.response.CatalogResponse;
import com.product.entity.Product;
import com.product.entity.Product.ProductStatus;
import com.product.exception.ProductNotFoundException;
import com.product.repository.ProductRepository;
import com.product.repository.ProductSpecs;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CatalogServiceImpl implements CatalogService {

    private final ProductRepository productRepository;
    private final InventoryClient inventoryClient;
    private final ProductCache productCache;



    @Override
    @Transactional(readOnly = true)
    public Page<CatalogResponse> searchProducts(CatalogQuery query, Pageable pageable,Product.ProductStatus status) {
        Specification<Product> spec = ProductSpecs.withStatus(query.getStatus());
        if (query.getQ() != null && !query.getQ().isBlank()) spec = spec.and(ProductSpecs.textContains(query.getQ()));
        else if(productCache.canCacheThisPageForDashBoard(pageable)) {
            return productCache.loadForDashBoard(pageable, status).slice(pageable);
        }

//        if (query.getMinPrice() != null) spec = spec.and(ProductSpecs.priceAtLeast(query.getMinPrice()));
//        if (query.getMaxPrice() != null) spec = spec.and(ProductSpecs.priceAtMost(query.getMaxPrice()));

        long totalRows = productRepository.countProductsByStatus(status);
        Page<Product> page = productRepository.findAll(spec, pageable);
        List<Product> products = page.getContent();

        Map<UUID, Integer> stock = stockFor(products);
        List<CatalogResponse> response = new ArrayList<>();

        for(Product p: products) {
            response.add(CatalogResponse.fromEntity(p, stock.getOrDefault(p.getId(), 0)));
        }

        return new PageImpl<>(response, pageable, totalRows);
    }

    @Override
    @Transactional(readOnly = true)
    public CatalogResponse getActiveProductById(UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ProductNotFoundException("Product not found"));

        Instant now = Instant.now();

        // Buyer DRAFT/ARCHIVED product nahi dekh sakta, ID pata ho tab bhi
//        if (now.isAfter(product.getEndTime()) || now.isBefore(product.getStartTime())) {
//            throw new ProductNotFoundException("Product not found");
//        }

        List<Integer> stock = inventoryClient.getTotalStockThatAdded(List.of(productId)).get(productId);


        return CatalogResponse.fromEntity(product, stock.get(1));
    }

    private Map<UUID, Integer> stockFor(List<Product> products) {
        List<UUID> idx = products.stream().map(Product::getId).toList();
        if (idx.isEmpty()) return Map.of();

        Map<UUID, List<Integer>> stocks = inventoryClient.getTotalStockThatAdded(idx);

        Map<UUID, Integer> map = new HashMap<>();
        for(int i=0;i<idx.size();i++) {
            map.put(idx.get(i), stocks.get(idx.get(i)).get(1));
        }

        return map;
    }
}