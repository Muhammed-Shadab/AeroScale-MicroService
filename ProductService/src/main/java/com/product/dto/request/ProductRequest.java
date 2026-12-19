package com.product.dto.request;

import com.product.entity.Product.ProductStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductRequest(

        @NotBlank(message = "Product name cannot be blank")
        @Size(max = 100, message = "Product name must not exceed 100 characters")
        String name,

        @Size(max = 5000, message = "Description must not exceed 5000 characters")
        String description,

        @NotNull(message = "Price is required")
        @DecimalMin(value = "0.01", message = "Price must be at least 0.01")
        BigDecimal price,

        ProductStatus status,

        @NotNull(message = "Please mention the start time")
        Instant startTime,

        @NotNull(message = "Please mention the end time")
        @Future(message = "End time must be in the future")
        Instant endTime,

        @NotNull(message = "Max items per user cannot be empty")
        @Min(value = 1, message = "Max items per user must be greater than 0")
        Integer maxItemPerUser,

        @NotNull(message = "Sale price is required")
        @DecimalMin(value = "0.01", message = "Sale price must be at least 0.01")
        BigDecimal salePrice,

        @NotNull(message = "Total quantity is required")
        @Min(value = 0, message = "Total quantity cannot be negative")
        Integer totalQuantity
) {}
