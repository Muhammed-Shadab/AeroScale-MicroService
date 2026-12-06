package com.product.dto.request;

import com.product.entity.Product.ProductStatus;
import jakarta.validation.constraints.*;



import java.math.BigDecimal;
import java.time.Instant;

import static io.lettuce.core.pubsub.PubSubOutput.Type.message;


public record ProductRequest(

        @NotBlank(message = "Product name cannot be blank")
        @Size(max = 100, message = "Product name must not exceed 100 characters")
        String name,

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        String description,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.01", message = "Price must be strictly greater than 0")
        BigDecimal price,

        ProductStatus status,

        @NotNull(message = "Please Mention the start time")
        Instant startTime,

        @NotNull(message = "Please Mention the end time")
        @Future(message = "End Time should be Greater then the current time")
        Instant endTime,

        @NotNull(message = "Max Item Per User cannot me empty")
        @Min(value = 1, message = "Max Item Per User should be greater then 0")
        Integer maxItemPerUser,

        @NotNull(message= "Sale Price should not be null!")
        @Min(value = 1, message = "Sale Price should Be Atleast 1")
        BigDecimal salePrice,

        @NotNull(message= "Total Quantity should not be null!")
        @Min(value = 0, message = "Total Quantity Cannot be negative")
        Integer totalQuantity
) {}

