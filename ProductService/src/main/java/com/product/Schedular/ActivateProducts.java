package com.product.Schedular;

import com.product.Client.InventoryClient;
import com.product.dto.response.ProductInfoForRedis;
import com.product.entity.Product;
import com.product.repository.ProductRepository;
import lombok.AllArgsConstructor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@RequiredArgsConstructor
@Service
@Slf4j
public class ActivateProducts {

    @Value("${schedular.activateProducts.time}")
    private int rate;

    private final ProductRepository productRepository;
    private final RedisTemplate<String, ProductInfoForRedis> redisTemplate;
    private final InventoryClient inventoryClient;

    @Scheduled(fixedRateString = "${schedular.activateProducts.time}")
    public void addActiveProductsIntRedis() {

        Instant now = Instant.now();
        Instant to = now.plus(rate + 60000, ChronoUnit.MILLIS);
        List<Product> productList = productRepository.getAllProductsWithStartTimeInThisDuration(now, to, Product.ProductStatus.SCHEDULED);

        List<UUID> uuidList = productList.stream()
                .map(Product::getId)
                .toList();


        Map<UUID, List<Integer>> stocksMetadata = inventoryClient.getTotalStockThatAdded(uuidList);


        Map<String,ProductInfoForRedis> mapToStore = new HashMap<>();


        productList.forEach((Product p) -> {
            var productInfo = ProductInfoForRedis.builder()
                    .sellerId(p.getSellerId())
                    .availableStock(stocksMetadata.get(p.getId()).get(1))
                    .maxItemPerUser(p.getMaxItemsPerUser())
                    .startTime(p.getStartTime())
                    .endTime(p.getEndTime())
                    .build();

            mapToStore.put("Products" + p.getId(), productInfo);
        });

        if(!mapToStore.isEmpty()) redisTemplate.opsForValue().multiSet(mapToStore);

        log.debug("Added " + mapToStore.size() + " Records in the redis");
    }

}


