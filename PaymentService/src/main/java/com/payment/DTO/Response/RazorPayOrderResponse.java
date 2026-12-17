package com.payment.DTO.Response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RazorPayOrderResponse {
    private String keyID;
    private BigDecimal amount;
    private String orderId;
}
