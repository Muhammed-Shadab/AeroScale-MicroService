package com.payment.controller;

import com.payment.DTO.Request.CreatePaymentOrderRequest;
import com.payment.DTO.Request.PaymentStatus;
import com.payment.DTO.Response.RazorPayOrderResponse;
import com.payment.Service.PaymentService;
import com.payment.Service.RazorpayWebhookService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tools.jackson.core.util.RecyclerPool;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;


@RestController
@RequestMapping("/api/pay")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final RazorpayWebhookService webhookService;


    @PostMapping("/create-order")
    public ResponseEntity<RazorPayOrderResponse> createOrder(@Valid @RequestBody CreatePaymentOrderRequest request) throws Exception {
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentService.createRazorPayOrder(request));
    }


    @PostMapping("/updatePaymentStatus")
    public ResponseEntity<Void> updatePaymentStatus(
            @Valid @RequestBody PaymentStatus paymentUpdate,
            @AuthenticationPrincipal(expression = "id") UUID buyerId) throws Exception {
        paymentService.updatePaymentStatus(paymentUpdate, buyerId);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/getRzrpOrderId/{orderId}")
    public ResponseEntity<String> getRzrpayOrderId(@PathVariable UUID orderId,
                                                   @AuthenticationPrincipal(expression = "id") UUID buyerId) {
        return ResponseEntity.ok().body(paymentService.getRazorPayOrderId(orderId));
    }

    @PostMapping("/webhook")
    public ResponseEntity<Void> webhook(
            @RequestBody byte[] body,
            @RequestHeader("X-Razorpay-Signature") String signature) {
        webhookService.handle(new String(body, StandardCharsets.UTF_8), signature);
        return ResponseEntity.ok().build();
    }

}