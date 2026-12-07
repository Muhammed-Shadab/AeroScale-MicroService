package com.product.cache;

import com.product.Client.InventoryClient;
import com.product.dto.response.CatalogResponse;
import com.product.dto.response.ProductResponse;
import com.product.entity.Product;
import com.product.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;

import java.util.*;

import static java.util.Collections.sort;

@Service
@RequiredArgsConstructor
public class ProductCache {
    private static final int maxPages = 40;
    private static final int maxPagesForDashboard = 40;

    private final ProductRepository productRepository;
    private final InventoryClient inventoryClient;

    public boolean canCacheThisPage(Pageable pageable) {
//        return (pageable.getPageNumber() + 1) * pageable.getPageSize() <= maxPages;
        return false;
    }

    public boolean canCacheThisPageForDashBoard(Pageable pageable) {
        return (pageable.getPageNumber() + 1) * pageable.getPageSize() <= maxPagesForDashboard;

    }


    @Cacheable(value = "Seller:Products", key = "#sellerId + '_' + #status")
    public ProductWindow load(UUID sellerId, Product.ProductStatus status) {
        Pageable pageable = PageRequest.of(0, maxPages, Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<Product> productsPage = productRepository.findAllBySellerId(sellerId, pageable, status);

        List<Product> productList = productsPage.getContent();
        List<UUID> productIdsList = new ArrayList<>();
        for(Product product: productList) productIdsList.add(product.getId());

        Map<UUID, List<Integer>> inventoryInfo = inventoryClient.getTotalStockThatAdded(productIdsList);
        List<ProductResponse> productResponseList = new ArrayList<>();
        for(int i=0;i<productIdsList.size();i++) {
            productResponseList.add(ProductResponse.fromEntity(productList.get(i),
                    inventoryInfo.get(productIdsList.get(i)).get(0),
                    inventoryInfo.get(productIdsList.get(i)).get(1)));
        }

        return new ProductWindow(productResponseList, productResponseList.size());
    }

    @Cacheable(value = "Product:Metadata", key = "#status")
    public ProductWindowForDashBoard loadForDashBoard(Pageable p, Product.ProductStatus status) {
        Pageable pageable = PageRequest.of(0, maxPagesForDashboard, p.getSort());
        Page<Product> productsPage = productRepository.findProductsByStatus(pageable, status);
        int totalPages = productRepository.countProductsByStatus(status);

        List<Product> productList = productsPage.getContent();
        List<UUID> idx = new ArrayList<>();

        for(Product pr: productList) {
            idx.add(pr.getId());
        }

        Map<UUID, List<Integer>> stocks = inventoryClient.getTotalStockThatAdded(idx);


        List<CatalogResponse> productResponseList = new ArrayList<>();
        for(int i=0;i<productList.size();i++) {
            productResponseList.add(CatalogResponse.fromEntity(productList.get(i), stocks.get(idx.get(i)).get(0)));
        }

        return new ProductWindowForDashBoard(productResponseList, totalPages);
    }
}
