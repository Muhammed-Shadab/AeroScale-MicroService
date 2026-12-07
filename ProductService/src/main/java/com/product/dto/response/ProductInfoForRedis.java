package com.product.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class ProductInfoForRedis {

    private UUID sellerId;
    private int availableStock;
    private int maxItemPerUser;
    private Instant startTime;
    private Instant endTime;

}
