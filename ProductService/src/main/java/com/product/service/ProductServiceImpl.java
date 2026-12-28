package com.product.service;

import com.product.Client.InventoryClient;
import com.product.cache.ProductCache;
import com.product.dto.request.ProductRequest;
import com.product.dto.request.RestockRequest;
import com.product.dto.response.ProductBasicInfo;
import com.product.dto.response.ProductBatchInfo;
import com.product.dto.response.ProductResponse;
import com.product.entity.Product;
import com.product.exception.ProductNotFoundException;
import com.product.exception.ProductUnavailableException;
import com.product.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;
    private final InventoryClient inventoryClient;
    private final ProductCache productCache;

    @Override
    @Transactional
    public ProductResponse createProduct(UUID sellerId, ProductRequest request , String imageUrl) {
        validateBusinessRules(request);

        Product product = Product.builder()
                .sellerId(sellerId)
                .name(request.name())
                .description((request.description()))
                .price(request.price())
                .imageUrl(imageUrl)
                .status(Product.ProductStatus.SCHEDULED)
                .startTime(request.startTime())
                .endTime(request.endTime())
                .maxItemsPerUser(request.maxItemPerUser())
                .salePrice(request.salePrice())
                .totalQuantity(request.totalQuantity())
                .build();
        Instant limit = Instant.now().plus(Duration.ofMinutes(6));
//        if(request.startTime().isBefore(Instant.now())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST , "Start time should be after than " + limit.toString());


        Product savedProduct = productRepository.save(product);
        inventoryClient.initializeInventory(savedProduct.getId(), request.totalQuantity());

        return ProductResponse.fromEntity(savedProduct, request.totalQuantity(), request.totalQuantity());
    }

    @Override
    @Transactional(readOnly = true)
    public ProductResponse getProductByIdAndSellerId(UUID productId, UUID sellerId) {
        Product product = fetchProduct(productId , sellerId);
        Map<UUID, List<Integer>> inventoryInfo = inventoryClient.getTotalStockThatAdded(List.of(productId));
        return ProductResponse.fromEntity(product, inventoryInfo.get(productId).get(0), inventoryInfo.get(productId).get(1));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductResponse> getAllProductsBySellerId(UUID sellerId, Pageable pageable,  Product.ProductStatus status, String q) {
        if(productCache.canCacheThisPage(pageable)) {
            return productCache.load(sellerId, status).slice(pageable);
        }

        Page<Product> productsPage = productRepository.findAllBySellerId(sellerId, pageable, status);
        List<ProductResponse> productResponseList = ProductsToProductResponse(productsPage.getContent());

        return new PageImpl<>(productResponseList, pageable, productResponseList.size());
    }


    @Override
    public List<ProductResponse> ProductsToProductResponse(List<Product> productList) {
        List<UUID> productIdsList = new ArrayList<>();
        for(Product product: productList) productIdsList.add(product.getId());

        Map<UUID, List<Integer>> inventoryInfo = inventoryClient.getTotalStockThatAdded(productIdsList);
        List<ProductResponse> productResponseList = new ArrayList<>();
        for(int i=0;i<productIdsList.size();i++) {
            productResponseList.add(ProductResponse.fromEntity(productList.get(i),
                    inventoryInfo.get(productIdsList.get(i)).get(0),
                    inventoryInfo.get(productIdsList.get(i)).get(1)));
        }
        return productResponseList;
    }

    @Override
    public boolean DoesProductExist(UUID productId) {
        return productRepository.existsById(productId);
    }

    @Override
    public void restockProduct(UUID productId, RestockRequest request, UUID sellerId) {
        Product product = fetchProduct(productId, sellerId);

        Instant now = Instant.now();
        Instant l = product.getStartTime().minus(Duration.ofMinutes(10));
        Instant r = product.getStartTime();

        if (now.isAfter(l) && now.isBefore(r)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "You cannot update stock now. Please wait for the sale to go live."
            );
        }



        inventoryClient.addStock(productId, request.quantity());
    }

    @Override
    public boolean DoesProductExistBySeller(UUID productId, UUID sellerId) {
        return productRepository.existsByIdAndSellerId(productId, sellerId);
    }

    @Override
    @Transactional
    public ProductResponse updateProduct(UUID productId, UUID sellerId, ProductRequest request , String imageUrl) {
        validateBusinessRules(request);
        Product product = fetchProduct(productId, sellerId);

        product.setName(request.name());
        product.setDescription(request.description());
        product.setPrice(request.price());
        // Status is optional in the shared create/update DTO. Do not overwrite
        // the persisted status with null when the caller omits it.
        if (request.status() != null) {
            product.setStatus(request.status());
        }
        product.setEndTime(request.endTime());
        product.setMaxItemsPerUser(request.maxItemPerUser());

        if (imageUrl != null) product.setImageUrl(imageUrl); // agar new img ayegi toh hi updte wnra no update

        Product updatedProduct = productRepository.save(product);
        return ProductResponse.fromEntity(updatedProduct, 0, 0);
    }

    @Override
    @Transactional
    public void deleteProduct(UUID productId, UUID sellerId) {
        Product product = fetchProduct(productId, sellerId);

        // IMP : DO NOT DO HARD DELETE.WE DO Soft delete: Change status to ARCHIVED.
        if(product.getStatus().toString().equals("ACTIVE") || product.getStatus().toString().equals("SCHEDULED"))
            product.setStatus(Product.ProductStatus.CANCELLED);

        productRepository.save(product);
    }

    @Override
    public ProductResponse getProductForCheckout(UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ProductNotFoundException("Product not found"));
        Instant now = Instant.now();

        if (now.isAfter(product.getEndTime()) || now.isBefore(product.getStartTime())) {
            throw new ProductUnavailableException("Product is no longer available for checkout.");
        }

        return ProductResponse.fromEntity(product, 0, 0);
    }



    @Override
    public Map<UUID, ProductBasicInfo> getProductBasicInfo(List<UUID> productIds) {
        Map<UUID, ProductBasicInfo> response = new HashMap<>();

        for(UUID productId: productIds) {
            Product product = productRepository.findById(productId)
                    .orElseThrow(() -> new ProductNotFoundException("Product is not Available!!"));

            response.put(productId, ProductBasicInfo.builder()
                    .imageUrl(product.getImageUrl())
                    .productName(product.getName())
                    .productId(product.getId())
                    .unitPrice(product.getPrice())
                    .build());
        }
        return response;
    }

    @Override
    public List<ProductResponse> getProductsByIds(
            Collection<UUID> productIds) {

        if (productIds == null || productIds.isEmpty()) {
            return List.of();
        }

        List<Product> productList = productRepository.findAllById(productIds);
        List<ProductResponse> res = new ArrayList<>();

        for(int i=0;i<productList.size();i++) {
            res.add(ProductResponse.fromEntity(productList.get(i), 0, 0));
        }
        return res;

    }

    /**
     * Retrieves product batch info including seller ID and effective sale price.
     */
    @Override
    @Transactional(readOnly = true)
    public Map<UUID, ProductBatchInfo> getProductBatchInfo(List<UUID> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }

        List<Product> products = productRepository.findAllById(productIds);
        Map<UUID, ProductBatchInfo> response = new HashMap<>();

        for (Product product : products) {
            BigDecimal effectivePrice = product.getSalePrice() != null
                    ? product.getSalePrice()
                    : product.getPrice();

            response.put(product.getId(), ProductBatchInfo.builder()
                    .productId(product.getId())
                    .sellerId(product.getSellerId())
                    .salePrice(effectivePrice)
                    .build());
        }

        return response;
    }


    private void validateBusinessRules(ProductRequest request) {
        if (request.startTime() != null && request.endTime() != null
                && !request.startTime().isBefore(request.endTime())) {
            throw new IllegalArgumentException("Product start time must be before its end time.");
        }

        if (request.price() != null && request.salePrice() != null
                && request.salePrice().compareTo(request.price()) > 0) {
            throw new IllegalArgumentException("Sale price cannot be greater than the regular price.");
        }
    }

    // Helper method to enforce data isolation (DRY Principle)
    private Product fetchProduct(UUID productId, UUID sellerId) {
        return productRepository.findByIdAndSellerId(productId, sellerId)
                .orElseThrow(() -> new ProductNotFoundException("Product not found or you do not have permission to access it"));
    }
}
