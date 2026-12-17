package com.inventory.DTO.Request;


import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
public class ReserveStock {

    @NotNull(message = "product Id Cannot Be null")
    private UUID productId;

    @Min(value = 1, message = "Product Stock Should be Greater Then zero")
    private int stock;

    @NotNull(message = "OrderId Is Null!!")
    private String orderId;

    @NotNull(message = "BuyerId is Null")
    private UUID buyerId;

    @Min(value = 1, message = "Amount Should be Greater Then zero")
    private BigDecimal amount;
}
