package com.product.Client;

import com.product.exception.InventoryServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryClient {

    private final RestClient restClient;

    @Value("${inventory.service.base-url:http://localhost:8084}")
    private String baseUrl;

    public void initializeInventory(UUID productId, int quantity) {
        execute("initialize inventory", () -> {
            restClient.put()
                    .uri(baseUrl + "/api/inv/initializeInventory/{productId}/{quantity}", productId, quantity)
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
    }

    public Map<UUID, List<Integer>> getTotalStockThatAdded(List<UUID> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }

        Map<UUID, List<Integer>> stockMetadata = execute("fetch stock metadata", () ->
                restClient.post()
                        .uri(baseUrl + "/api/inv/getStockMetaData")
                        .body(productIds)
                        .retrieve()
                        .body(new ParameterizedTypeReference<Map<UUID, List<Integer>>>() {})
        );

        // Expected shape for each product: [totalStockAdded, availableStock].
        // Validate it here so callers never fail later with a NullPointerException.
        if (stockMetadata == null) {
            throw new InventoryServiceException("Inventory Service returned an empty stock response.");
        }

        for (UUID productId : productIds) {
            List<Integer> values = stockMetadata.get(productId);
            if (values == null || values.size() < 2 || values.get(0) == null || values.get(1) == null) {
                throw new InventoryServiceException(
                        "Inventory Service returned incomplete stock metadata for product " + productId
                );
            }
        }

        return stockMetadata;
    }

    public void addStock(UUID productId, Integer quantity) {
        execute("add stock", () -> {
            restClient.put()
                    .uri(baseUrl + "/api/inv/addStock/{productId}/{quantity}", productId, quantity)
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
    }

    private <T> T execute(String operation, Supplier<T> action) {
        try {
            return action.get();
        } catch (RestClientException ex) {
            log.error("Inventory Service failed during operation: {}", operation, ex);
            throw new InventoryServiceException(
                    "Inventory Service is unavailable or returned an unsuccessful response.",
                    ex
            );
        }
    }
}
