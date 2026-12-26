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

import java.time.Duration;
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
    private final RedisTemplate<String, String> redisTemplate;
    private final InventoryClient inventoryClient;

    @Scheduled(fixedRateString = "${schedular.activateProducts.time}")
    public void addActiveProductsIntRedis() {

        Instant now = Instant.now();
        Instant to = now.plus(rate + 60000, ChronoUnit.MILLIS);
        List<Product> productList = productRepository.getAllProductsWithStartTimeInThisDuration(now, to, Product.ProductStatus.SCHEDULED);

        List<UUID> uuidList = productList.stream()
                .map(Product::getId)
                .toList();


        if(!uuidList.isEmpty()) {
            Map<UUID, List<Integer>> stocksMetadata = inventoryClient.getTotalStockThatAdded(uuidList);


            productList.forEach((Product p) -> {
                String key = "Products:" + p.getId();

                Map<String, String> map = Map.of(
                        "sellerId",       p.getSellerId().toString(),
                        "availableStock", String.valueOf(stocksMetadata.get(p.getId()).get(1)),
                        "price", String.valueOf(p.getSalePrice()),
                        "maxItemPerUser", String.valueOf(p.getMaxItemsPerUser()),
                        "startTime",      String.valueOf(p.getStartTime().toEpochMilli()),
                        "endTime",        String.valueOf(p.getEndTime().toEpochMilli())

                );

                redisTemplate.opsForHash().putAll(key, map);

                Duration ttl = Duration.between(
                    p.getStartTime(),
                        p.getEndTime()
                ).plusHours(1);

                redisTemplate.expire(key, ttl);

            });


        }




    }

}


